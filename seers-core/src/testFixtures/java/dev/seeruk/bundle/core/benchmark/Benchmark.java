package dev.seeruk.bundle.core.benchmark;

import it.unimi.dsi.fastutil.longs.LongArrayList;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Times code over many runs, once it's warmed up so Java has loaded and optimized it, like Go's
 * benchmarks. Each result is printed with the last run's (from the mod's
 * {@code build/benchmarks} folder), so the effect of a change shows straight away.
 */
public final class Benchmark {
    private static final Duration WARM_UP = Duration.ofSeconds(2);
    private static final Duration MEASURED = Duration.ofSeconds(3);
    private static final int MIN_RUNS = 10;

    // Set by the benchmark task. Results aren't saved without it.
    private static final String RESULTS_DIR = "bundle.benchmarks.dir";

    // What each run returns goes here, so Java can't skip work whose result is never used
    private static volatile Object sink;

    private Benchmark() {}

    /**
     * Whether benchmarks were asked for, i.e. a benchmark task is running them, so a benchmark in
     * a GameTest, which always runs with the others, can skip itself otherwise.
     */
    public static boolean requested() {
        return System.getProperty(RESULTS_DIR) != null;
    }

    /**
     * Times {@code code}: its first run, then its runs after a warm-up. Prints the result, and,
     * when run by the benchmark task, saves the result as the last run.
     *
     * @param name What's timed, e.g. {@code leaders.rank_all.500_players}. It names the file the
     *             result is saved in, so the name must be unique in the mod.
     * @param code The code to time, returning whatever it works out.
     */
    public static Result time(String name, Supplier<?> code) {
        final var first = timeRun(code);

        final var warmUpEnds = System.nanoTime() + WARM_UP.toNanos();
        while (System.nanoTime() < warmUpEnds) {
            timeRun(code);
        }

        final var runs = new LongArrayList();
        final var measuredEnds = System.nanoTime() + MEASURED.toNanos();
        while (System.nanoTime() < measuredEnds || runs.size() < MIN_RUNS) {
            runs.add(timeRun(code));
        }

        final var result = Result.of(name, first, runs.toLongArray());
        report(result);
        return result;
    }

    private static long timeRun(Supplier<?> code) {
        final var started = System.nanoTime();
        sink = code.get();
        return System.nanoTime() - started;
    }

    // Prints the result, with the last run's median, then saves it as the last run
    private static void report(Result result) {
        final var dir = Optional.ofNullable(System.getProperty(RESULTS_DIR)).map(Path::of);
        final var file = dir.map(found -> found.resolve(result.name() + ".txt"));
        final var last = file.flatMap(Benchmark::lastMedian);

        System.out.println("BENCHMARK " + result.summary() + last.map(
            median -> ", was %s (%+.0f%%)".formatted(millis(median), 100.0 * (result.median() - median) / median)
        ).orElse(""));

        file.ifPresent(found -> {
            try {
                Files.createDirectories(found.getParent());
                Files.writeString(found, result.median() + "\n" + result.summary() + "\n");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    // The median saved by the last run, in nanoseconds, if there was one
    private static Optional<Long> lastMedian(Path file) {
        try {
            return Optional.of(Long.parseLong(Files.readAllLines(file).getFirst().strip()));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static String millis(long nanos) {
        return String.format(Locale.ROOT, "%.3f ms", nanos / 1_000_000.0);
    }

    /**
     * How long the code took, in nanoseconds.
     *
     * @param name   What was timed.
     * @param first  Its first run. Only the first benchmark in a class runs on a fresh JVM (the
     *               task runs each class on its own), so only its first run is cold.
     * @param runs   How many times it was run after warming up.
     * @param median The middle of those runs.
     * @param p95    The run that 95% of them were as quick as.
     * @param min    The quickest of them.
     */
    public record Result(String name, long first, int runs, long median, long p95, long min) {
        static Result of(String name, long first, long[] runs) {
            final var sorted = runs.clone();
            Arrays.sort(sorted);
            return new Result(
                name,
                first,
                sorted.length,
                sorted[sorted.length / 2],
                sorted[Math.min(sorted.length - 1, (int) (sorted.length * 0.95))],
                sorted[0]
            );
        }

        public String summary() {
            return "%s: median %s, p95 %s, min %s, first %s, %d runs".formatted(
                name,
                millis(median),
                millis(p95),
                millis(min),
                millis(first),
                runs
            );
        }
    }
}
