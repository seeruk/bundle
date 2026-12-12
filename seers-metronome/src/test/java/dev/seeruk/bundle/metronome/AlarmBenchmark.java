package dev.seeruk.bundle.metronome;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.function.LongConsumer;

@EnabledOnOs(OS.MAC)
public class AlarmBenchmark {
    // Times whole waits, with and without an alarm, so the closer to the time in its name, the
    // better. How late the ones without are depends on how the JVM was started: up to 5ms from a
    // terminal, but up to 75ms from launchd.

    @BenchmarkTest
    void waiting() throws IOException {
        final var alarm = Alarm.start();

        for (final var millis : List.of(1, 10, 45)) {
            final var nanos = millis * 1_000_000L;
            Benchmark.time("metronome.wait_" + millis + "ms.without_alarm", () -> park(nanos, _ -> {}));
            Benchmark.time("metronome.wait_" + millis + "ms.with_alarm", () -> park(nanos, alarm::wakeAfter));
        }
    }

    // Parks until all of the time has passed, like the server does, as a thread can wake up early.
    // Returns how many times it had to park.
    private static int park(long nanos, LongConsumer beforeParking) {
        final var ends = System.nanoTime() + nanos;
        var parks = 0;
        for (var left = nanos; left > 0; left = ends - System.nanoTime()) {
            beforeParking.accept(left);
            LockSupport.parkNanos(left);
            parks++;
        }
        return parks;
    }
}
