package dev.seeruk.bundle.leaders;

import com.mojang.serialization.Codec;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.stats.StatTotals;
import dev.seeruk.bundle.core.storage.WorldStorage;
import dev.seeruk.bundle.leaders.Leaderboard.Standing;
import dev.seeruk.bundle.leaders.LeadersConfig.Category;
import dev.seeruk.bundle.leaders.api.LeaderEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static dev.seeruk.bundle.leaders.SeersLeaders.MOD_ID;

/**
 * Each category's leaderboard, worked out from every player's stats.
 */
public final class Leaders {
    // Each category's ranked players, by category ID. Concurrent, as it's read from many threads.
    private static final Map<String, List<Standing>> BOARDS = new ConcurrentHashMap<>();

    // The full player order as of the last refresh, so ties keep their order after a restart.
    private static final WorldStorage<Map<String, List<UUID>>> RANKINGS = WorldStorage.create(
        MOD_ID, "leaders", Codec.unboundedMap(Codec.STRING, UUIDUtil.STRING_CODEC.listOf()), Map::of
    );

    // The `StatTotals` for each group of categories that are added up together (see `totals`), kept
    // between refreshes, so which categories a stat is in is only worked out once
    private static final Map<List<Category>, StatTotals<String>> TOTALS = new ConcurrentHashMap<>();

    // Each periodic category's ranked players when its last period ended, by category ID
    private static final WorldStorage<Map<String, List<Standing>>> RESULTS = WorldStorage.create(
        MOD_ID, "results", Codec.unboundedMap(Codec.STRING, Standing.CODEC.listOf()), Map::of
    );

    private Leaders() {}

    /**
     * Ranks every category again from players' current stats (see {@link #refresh(MinecraftServer,
     * LeadersConfig, List, Map)}).
     */
    public static void refresh(MinecraftServer server, LeadersConfig config) {
        refresh(server, config, config.categories(), AllPlayerStats.read(server));
    }

    /**
     * Ranks the categories again from the stats, firing {@link LeaderEvents#CHANGED} for any with a
     * new leader and announcing them together, then updates loaded leader mannequins.
     *
     * @param server     The server.
     * @param config     The config the categories are from.
     * @param categories The categories to rank.
     * @param stats      Every player's stats, as they are now (see {@link AllPlayerStats#read}).
     */
    public static void refresh(
        MinecraftServer server,
        LeadersConfig config,
        List<Category> categories,
        Map<UUID, Map<String, Integer>> stats
    ) {
        final var totals = totals(server, categories, stats);
        final var changes = new ArrayList<LeaderEvents.Change>();

        for (final var category : categories) {
            final var previous = Optional.ofNullable(RANKINGS.get(server).get(category.id()));
            final var board = Leaderboard.rank(totals.get(category.id()), previous.orElse(List.of()));
            BOARDS.put(category.id(), board);
            recordRanking(server, category, previous, board.stream().map(Standing::player).toList())
                .ifPresent(changes::add);
        }

        LeaderAnnouncements.announce(server, config, changes);
        LeaderMannequins.showAll(config);
    }

    /**
     * Who is sitting in the seat, as of the last refresh, if anyone.
     */
    public static Optional<Standing> standing(Seat seat) {
        return at(BOARDS.getOrDefault(seat.category(), List.of()), seat);
    }

    /**
     * Who was sitting in the seat when its category's last period ended, if anyone.
     */
    public static Optional<Standing> previous(MinecraftServer server, Seat seat) {
        return at(RESULTS.get(server).getOrDefault(seat.category(), List.of()), seat);
    }

    /**
     * Saves the period's categories' boards, as of the last refresh, as their final results,
     * replacing the last period's. Returns the winner of each that anyone scored in.
     */
    public static List<LeaderEvents.Winner> saveFinalResults(MinecraftServer server, LeadersConfig config, String period) {
        final var results = new HashMap<>(RESULTS.get(server));
        final var winners = new ArrayList<LeaderEvents.Winner>();
        for (final var category : config.categoriesIn(period)) {
            final var board = BOARDS.getOrDefault(category.id(), List.of());
            // Only as many ranks as a seat can show are kept, so the saved data stays small
            results.put(category.id(), List.copyOf(board.subList(0, Math.min(board.size(), Seat.MAX_RANK))));
            board.stream().findFirst().ifPresent(winner -> winners.add(new LeaderEvents.Winner(
                category.id(),
                category.displayTitle(),
                winner.player(),
                winner.value(),
                category.unit().format(winner.value())
            )));
        }

        RESULTS.set(server, Map.copyOf(results));
        return List.copyOf(winners);
    }

    public static void clear() {
        BOARDS.clear();
        TOTALS.clear();
    }

    // Each category's total for each player, by category ID. Categories in the same period are
    // added up together, from players' stats since it started, and categories without a period are
    // added up together, from all of each player's stats.
    private static Map<String, Map<UUID, Long>> totals(
        MinecraftServer server,
        List<Category> categories,
        Map<UUID, Map<String, Integer>> stats
    ) {
        final var byPeriod = categories.stream().collect(Collectors.groupingBy(Category::period));

        final var totals = new HashMap<String, Map<UUID, Long>>();
        for (final var entry : byPeriod.entrySet()) {
            final var group = TOTALS.computeIfAbsent(entry.getValue(), Leaders::statTotals);
            if (entry.getKey().isEmpty()) {
                totals.putAll(group.sum(stats));
            } else {
                totals.putAll(totalsSinceStart(server, entry.getKey().get(), group, stats));
            }
        }
        return totals;
    }

    // The group's totals from what's changed since the period started, or nobody's if it hasn't
    private static Map<String, Map<UUID, Long>> totalsSinceStart(
        MinecraftServer server,
        String period,
        StatTotals<String> group,
        Map<UUID, Map<String, Integer>> stats
    ) {
        final var atStart = Periods.atStart(server, period);
        if (atStart.isEmpty()) {
            return group.sum(Map.of());
        }
        return group.sumSince(stats, atStart.get());
    }

    private static StatTotals<String> statTotals(List<Category> categories) {
        return StatTotals.of(categories.stream().collect(Collectors.toMap(Category::id, Category::stats)));
    }

    private static Optional<Standing> at(List<Standing> board, Seat seat) {
        return seat.rank() <= board.size() ? Optional.of(board.get(seat.rank() - 1)) : Optional.empty();
    }

    // Saves the full order and returns a change if the first place belongs to someone else now.
    private static Optional<LeaderEvents.Change> recordRanking(
        MinecraftServer server, Category category, Optional<List<UUID>> previous, List<UUID> ranking
    ) {
        if (previous.filter(ranking::equals).isPresent()) {
            return Optional.empty();
        }

        RANKINGS.update(
            server, rankings -> {
                final var updated = new HashMap<>(rankings);
                updated.put(category.id(), ranking);
                return Map.copyOf(updated);
            }
        );

        final var leader = ranking.stream().findFirst();
        // A new category starts quietly. A previously empty category can gain a leader.
        return previous.map(players -> players.stream().findFirst()).filter(old -> !old.equals(leader)).map(old -> {
            // Only someone taking the lead from someone else is news. Being first in an empty
            // category isn't, and nor is a period starting again with nobody in the lead.
            final var announceable = old.isPresent() && leader.isPresent() && category.announceChanges();
            final var change = new LeaderEvents.Change(
                category.id(),
                category.displayTitle(),
                old,
                leader,
                announceable
            );
            LeaderEvents.CHANGED.invoker().onLeaderChanged(server, change);
            return change;
        });
    }

    /**
     * Forgets the final results of categories that aren't in the config any more.
     */
    public static void forgetRemovedResults(MinecraftServer server, LeadersConfig config) {
        final var ids = config.categories().stream().map(Category::id).toList();
        final var results = RESULTS.get(server);
        if (!ids.containsAll(results.keySet())) {
            final var kept = new HashMap<>(results);
            kept.keySet().retainAll(ids);
            RESULTS.set(server, Map.copyOf(kept));
        }
    }

    static void forgetRemovedRankings(MinecraftServer server, LeadersConfig config) {
        final var ids = config.categories().stream().map(Category::id).toList();
        final var rankings = RANKINGS.get(server);
        if (!ids.containsAll(rankings.keySet())) {
            final var kept = new HashMap<>(rankings);
            kept.keySet().retainAll(ids);
            RANKINGS.set(server, Map.copyOf(kept));
        }
    }
}
