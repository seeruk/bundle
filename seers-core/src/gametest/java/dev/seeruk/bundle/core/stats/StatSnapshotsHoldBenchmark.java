package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.SyntheticStats;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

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
                final var moments = new AtomicLong();
                Benchmark.time("core.snapshots.hold." + players + "_players", () -> hold(server, moments, stats));
            }
        } finally {
            StatSnapshots.release(server, HOLDER);
        }

        helper.succeed();
    }

    // Holds a snapshot of the stats for the next moment, returning that moment
    private static Instant hold(MinecraftServer server, AtomicLong moments, Map<UUID, Map<String, Integer>> stats) {
        final var at = Instant.EPOCH.plusSeconds(moments.getAndIncrement());
        StatSnapshots.hold(server, HOLDER, at, stats);
        return at;
    }
}
