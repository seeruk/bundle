package dev.seeruk.bundle.leaders;

import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.BenchmarkTest;
import dev.seeruk.bundle.core.benchmark.SyntheticStats;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.stats.StatTotals;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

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

    // Ranks every category's players, as `Leaders.refresh` does, as if none were in a period
    private static Map<String, List<Leaderboard.Standing>> rankAll(Map<UUID, Map<String, Integer>> stats) {
        final var selections = config.categories().stream()
            .collect(Collectors.toMap(LeadersConfig.Category::id, LeadersConfig.Category::stats));
        final var totals = StatTotals.sum(selections, stats);

        final var boards = new HashMap<String, List<Leaderboard.Standing>>();
        totals.forEach((category, players) -> boards.put(category, Leaderboard.rank(players, List.of())));
        return boards;
    }

    @BenchmarkTest
    void rankingEveryCategory() {
        for (final var players : List.of(10, 50, 200, 500)) {
            final var stats = SyntheticStats.players(players, STATS_EACH, 1);
            Benchmark.time("leaders.rank_all." + players + "_players", () -> rankAll(stats));
        }
    }
}
