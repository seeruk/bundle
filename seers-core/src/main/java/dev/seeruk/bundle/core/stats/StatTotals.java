package dev.seeruk.bundle.core.stats;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

/**
 * Stat selections, by key (e.g. a category's ID), that players' stats are added up by together.
 * Which selections each stat is in is only worked out the first time its name is seen, so it's
 * best kept for as long as its selections are used.
 */
public final class StatTotals<K> {
    private final List<K> keys;
    private final List<StatSelection> selections;

    // Which selections each stat is in, as indexes in `keys`, by the stat's name. Concurrent, as a
    // `StatTotals` can be used from any thread.
    private final Map<String, int[]> selectionsByStat = new ConcurrentHashMap<>();

    private StatTotals(List<K> keys, List<StatSelection> selections) {
        this.keys = keys;
        this.selections = selections;
    }

    /**
     * @param selections The selections, by key.
     */
    public static <K> StatTotals<K> of(Map<K, StatSelection> selections) {
        final var keys = List.copyOf(selections.keySet());
        return new StatTotals<>(keys, keys.stream().map(selections::get).toList());
    }

    /**
     * Each selection's total for each player, by the selection's key. Every player has a total for
     * every selection, which is 0 if none of their stats are in it. Each of a player's stats is
     * looked at once, however many selections there are.
     *
     * @param stats Each player's stat values, by UUID.
     */
    public <N extends Number> Map<K, Map<UUID, Long>> sum(Map<UUID, Map<String, N>> stats) {
        final var totals = emptyTotals();
        for (final var player : stats.entrySet()) {
            final var sums = new long[keys.size()];
            for (final var stat : player.getValue().entrySet()) {
                add(sums, stat.getKey(), stat.getValue().longValue());
            }
            put(totals, player.getKey(), sums);
        }
        return totals;
    }

    /**
     * Each selection's total for each player, as with {@link #sum}, counting only what each stat
     * has counted since {@code before}, including reset stats missing from {@code stats}, as
     * {@link StatChanges#since} does, without building the changes first.
     *
     * @param stats  Each player's stat values now, by UUID.
     * @param before Each player's stat values before, by UUID. Stats missing from it count from 0.
     * @param resets The stats that have been reset since {@code before}, with what each counts on
     *               top of its value (see {@link StatChanges#withResets}), by UUID.
     */
    public Map<K, Map<UUID, Long>> sumSince(
        Map<UUID, Map<String, Integer>> stats,
        Map<UUID, Map<String, Integer>> before,
        Map<UUID, Map<String, Long>> resets
    ) {
        final var totals = emptyTotals();
        final var players = new HashSet<>(stats.keySet());
        players.addAll(resets.keySet());
        for (final var player : players) {
            final var values = stats.getOrDefault(player, Map.of());
            final var was = before.getOrDefault(player, Map.of());
            final var reset = resets.getOrDefault(player, Map.of());
            final var sums = new long[keys.size()];
            for (final var stat : values.entrySet()) {
                final var change = StatChanges.change(stat.getValue(), was.getOrDefault(stat.getKey(), 0), reset.get(stat.getKey()));
                if (change > 0) {
                    add(sums, stat.getKey(), change);
                }
            }
            // Reset, and missing since (e.g. a score that's been removed), so its value counts as 0
            reset.forEach((name, counted) -> {
                if (!values.containsKey(name) && counted > 0) {
                    add(sums, name, counted);
                }
            });
            put(totals, player, sums);
        }
        return totals;
    }

    // A total map for each selection, by key, with nobody in them yet
    private Map<K, Map<UUID, Long>> emptyTotals() {
        final var totals = new HashMap<K, Map<UUID, Long>>();
        keys.forEach(key -> totals.put(key, new HashMap<>()));
        return totals;
    }

    // Adds the value to the sums of the selections the stat is in, in the order of `keys`
    private void add(long[] sums, String name, long value) {
        for (final var index : selectionsByStat.computeIfAbsent(name, this::selectionsIncluding)) {
            sums[index] += value;
        }
    }

    // Puts the player's sums, in the order of `keys`, into each selection's totals
    private void put(Map<K, Map<UUID, Long>> totals, UUID player, long[] sums) {
        for (var index = 0; index < keys.size(); index++) {
            totals.get(keys.get(index)).put(player, sums[index]);
        }
    }

    // The indexes in `keys` of the selections the stat is in
    private int[] selectionsIncluding(String name) {
        return IntStream.range(0, selections.size())
            .filter(index -> selections.get(index).matches(name))
            .toArray();
    }
}
