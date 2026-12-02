package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.benchmark.SyntheticStats;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.time.Instant;
import java.util.List;

public class StatSnapshotsBenchmark {
    // Times what's encoded for saving when a period rolls over, as an autosave does on the server
    // thread. Only the period's new snapshot is saved, however many others are held (one for each
    // period, with the shipped configs). Each player has 700 stats.

    private static final int STATS_EACH = 700;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BenchmarkTest
    void savingWhenAPeriodRollsOver() {
        for (final var players : List.of(50, 200, 500)) {
            final var snapshot = new StatSnapshots.Snapshot(Instant.EPOCH, SyntheticStats.players(players, STATS_EACH, 0));
            Benchmark.time(
                "core.snapshots.save_on_rollover." + players + "_players",
                () -> StatSnapshots.Snapshot.CODEC.encodeStart(NbtOps.INSTANCE, snapshot).getOrThrow()
            );
        }
    }
}
