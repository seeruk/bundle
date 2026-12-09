package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.benchmark.SyntheticStats;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.util.List;
import java.util.Map;

public class StatChangesBenchmark {
    // Times working out what's changed since a period started, as Leaders' refresh does for each
    // period its categories use. Each player has 700 stats, and a tenth of them went up since.

    private static final int STATS_EACH = 700;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BenchmarkTest
    void changesSinceAPeriodStarted() {
        for (final var players : List.of(50, 200, 500)) {
            final var before = SyntheticStats.players(players, STATS_EACH, 1);
            final var current = SyntheticStats.later(before, 10);
            Benchmark.time("core.stat_changes.since." + players + "_players", () -> StatChanges.since(current, before, Map.of()));
        }
    }
}
