package dev.seeruk.bundle.core.stats;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Utilities for adding up players' stats by stat selection.
 */
public final class StatTotals {
    private StatTotals() {}

    /**
     * Each selection's total for each player, by the selection's key. Every player has a total for
     * every selection, which is 0 if none of their stats are in it. Each of a player's stats is
     * looked at once, however many selections there are.
     *
     * @param selections The selections, by key, e.g. a category's ID.
     * @param stats      Each player's stat values, by UUID.
     */
    public static <K> Map<K, Map<UUID, Long>> sum(
        Map<K, StatSelection> selections,
        Map<UUID, Map<String, Integer>> stats
    ) {
        final var keys = List.copyOf(selections.keySet());
        // Which selections each stat is in, as indexes in `keys`, worked out once for each name
        final var selectionsByStat = new HashMap<String, int[]>();

        final var totals = new HashMap<K, Map<UUID, Long>>();
        keys.forEach(key -> totals.put(key, new HashMap<>()));
        for (final var player : stats.entrySet()) {
            final var sums = playerSums(player.getValue(), keys, selections, selectionsByStat);
            for (var index = 0; index < keys.size(); index++) {
                totals.get(keys.get(index)).put(player.getKey(), sums[index]);
            }
        }
        return totals;
    }

    // The player's total for each selection, in the order of `keys`
    private static <K> long[] playerSums(
        Map<String, Integer> values,
        List<K> keys,
        Map<K, StatSelection> selections,
        Map<String, int[]> selectionsByStat
    ) {
        final var sums = new long[keys.size()];
        for (final var stat : values.entrySet()) {
            final var including = selectionsByStat.computeIfAbsent(
                stat.getKey(),
                name -> selectionsIncluding(name, keys, selections)
            );
            for (final var index : including) {
                sums[index] += stat.getValue();
            }
        }
        return sums;
    }

    // The indexes in `keys` of the selections the stat is in
    private static <K> int[] selectionsIncluding(String name, List<K> keys, Map<K, StatSelection> selections) {
        return IntStream.range(0, keys.size())
            .filter(index -> selections.get(keys.get(index)).matches(name))
            .toArray();
    }
}
