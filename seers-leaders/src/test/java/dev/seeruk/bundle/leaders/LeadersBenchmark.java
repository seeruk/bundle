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
    // The shipped config's categories are ranked, as a refresh does, from synthetic stats for each
    // number of players. Each has 700 stats, as an active player does.

    private static final int STATS_EACH = 700;

    private static LeadersConfig config;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        config = DistConfigs.read(SeersLeaders.MOD_ID, ModConfig.CONFIG, LeadersConfig.CODEC);
    }

    // The categories' totals, as `Leaders` keeps them between refreshes
    private static StatTotals<String> statTotals(List<LeadersConfig.Category> categories) {
        return StatTotals.of(categories.stream()
            .collect(Collectors.toMap(LeadersConfig.Category::id, LeadersConfig.Category::stats)));
    }

    // Each category's players, ranked by their totals
    private static Map<String, List<Leaderboard.Standing>> rank(Map<String, Map<UUID, Long>> totals) {
        final var boards = new HashMap<String, List<Leaderboard.Standing>>();
        totals.forEach((category, players) -> boards.put(category, Leaderboard.rank(players, List.of())));
        return boards;
    }

    @BenchmarkTest
    void rankingEveryCategory() {
        for (final var players : List.of(10, 50, 200, 500)) {
            // Ranks every category, as `Leaders.refresh` does, as if none were in a period
            final var stats = SyntheticStats.players(players, STATS_EACH, 1);
            final var totals = statTotals(config.categories());
            Benchmark.time("leaders.rank_all." + players + "_players", () -> rank(totals.sum(stats)));
        }
    }

    @BenchmarkTest
    void rankingMonthlyCategories() {
        for (final var players : List.of(10, 50, 200, 500)) {
            final var atStart = SyntheticStats.players(players, STATS_EACH, 1);
            // A tenth of each player's stats have gone up since the month started
            final var stats = SyntheticStats.later(atStart, 10);
            final var totals = statTotals(config.categoriesIn("monthly"));
            Benchmark.time("leaders.rank_monthly." + players + "_players", () -> rank(totals.sumSince(stats, atStart, Map.of())));
        }
    }
}
