package dev.seeruk.bundle.leaders;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.benchmark.SyntheticStats;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class LeadersBenchmark {
    // Every category in the shipped config is ranked, as a refresh does, from synthetic stats for
    // each number of players. Each has 700 stats, as an active player does.

    private static final int STATS_EACH = 700;

    private static LeadersConfig config;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        config = DistConfigs.read(SeersLeaders.MOD_ID, ModConfig.CONFIG, LeadersConfig.CODEC);
    }

    // Ranks every category's players, as `Leaders.refresh` does
    private static Map<String, List<Leaderboard.Standing>> rankAll(Map<UUID, Map<String, Integer>> stats) {
        final var boards = new HashMap<String, List<Leaderboard.Standing>>();
        for (final var category : config.categories()) {
            final var totals = new HashMap<UUID, Long>();
            stats.forEach((player, values) -> totals.put(player, category.stats().sum(values)));
            boards.put(category.id(), Leaderboard.rank(totals, List.of()));
        }
        return boards;
    }

    @BenchmarkTest
    void rankingEveryCategory() {
        for (final var players : List.of(50, 200, 500)) {
            final var stats = SyntheticStats.players(players, STATS_EACH, 1);
            Benchmark.time("leaders.rank_all." + players + "_players", () -> rankAll(stats));
        }
    }
}
