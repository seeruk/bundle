package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.SyntheticStats;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.time.Instant;
import java.util.List;

public class StatSnapshotsHoldBenchmark {
    // Times holding a new snapshot, as a period does when it starts again. Each run stands for a
    // new moment, so it's never shared with the last. It only runs when the benchmark task asks for
    // it (see `Benchmark.requested`), and lets go of its snapshot afterwards.

    private static final int STATS_EACH = 700;
    private static final String HOLDER = "benchmark:hold";

    @GameTest
    public void holdingANewSnapshot(GameTestHelper helper) {
        if (!Benchmark.requested()) {
            helper.succeed();
            return;
        }

        final var server = helper.getLevel().getServer();
        try {
            for (final var players : List.of(10, 50, 200, 500)) {
                final var stats = SyntheticStats.players(players, STATS_EACH, 1);
                final var moments = new long[] {0};
                Benchmark.time("core.snapshots.hold." + players + "_players", () -> {
                    StatSnapshots.hold(server, HOLDER, Instant.EPOCH.plusSeconds(moments[0]++), stats);
                    return moments[0];
                });
            }
        } finally {
            StatSnapshots.release(server, HOLDER);
        }

        helper.succeed();
    }
}
