package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.api.StatEvents.StatReset;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Utilities for comparing players' stats over time, e.g. with a {@link StatSnapshots snapshot}.
 * Stats are shaped like {@link AllPlayerStats#read}, so any result can be summed by a
 * {@link StatSelection} the same way.
 *
 * <p>Stats are counted much like Prometheus counts a counter. A stat that's been reset, i.e. gone
 * down (see {@link #withResets}), counts up from what it went down to, on top of what it had
 * counted before it was reset.
 */
public final class StatChanges {
    private StatChanges() {}

    /**
     * Returns how much each stat has counted since {@code before}, leaving out stats that haven't
     * counted anything. Stats missing from {@code before} count from 0, and a stat that's been
     * reset, but is missing from {@code current}, counts as having a value of 0.
     *
     * @param current Each player's stat values now, by UUID.
     * @param before  Each player's stat values before, by UUID.
     * @param resets  The stats that have been reset since {@code before}, with what each counts on
     *                top of its value (see {@link #withResets}), by UUID.
     */
    public static Map<UUID, Map<String, Long>> since(
        Map<UUID, Map<String, Integer>> current,
        Map<UUID, Map<String, Integer>> before,
        Map<UUID, Map<String, Long>> resets
    ) {
        final var changes = new HashMap<UUID, Map<String, Long>>();
        current.forEach((player, values) -> {
            final var was = before.getOrDefault(player, Map.of());
            final var reset = resets.getOrDefault(player, Map.of());
            final var changed = new HashMap<String, Long>();
            values.forEach((name, value) -> {
                final var change = change(value, was.getOrDefault(name, 0), reset.get(name));
                if (change > 0) {
                    changed.put(name, change);
                }
            });
            changes.put(player, changed);
        });
        resets.forEach((player, reset) -> reset.forEach((name, counted) -> {
            // Reset, and missing since (e.g. a score that's been removed), so its value counts as 0
            if (!current.getOrDefault(player, Map.of()).containsKey(name) && counted > 0) {
                changes.computeIfAbsent(player, ignored -> new HashMap<>()).put(name, counted);
            }
        }));
        return changes;
    }

    /**
     * How much one stat has counted since it was {@code start}. A stat that's been reset counts on
     * from what it was reset to, on top of what it had counted before. One that's below
     * {@code start} without a recorded reset went down without being seen (e.g. while the mod
     * wasn't installed), so it counts from 0.
     *
     * @param value The stat's value now.
     * @param start Its value before.
     * @param reset What it counts on top of its value, if it's been reset, or {@code null} if not.
     */
    static long change(int value, int start, @Nullable Long reset) {
        if (reset != null) {
            return reset + value;
        }
        if (value < start) {
            return value;
        }
        return (long) value - start;
    }

    /**
     * Returns {@code resets} with the stats in {@code resetting} added, as they're being reset.
     * Each stat's reset is what it's counted since {@code before} (see {@link #change}), less the
     * value it's reset to. Adding the stat's value from then on to its reset gives what it's
     * counted since {@code before}.
     *
     * @param resetting The stats being reset, with their values before and after, by each
     *                  player's UUID.
     * @param before    Each player's stat values before, by UUID.
     * @param resets    The stats that have been reset since {@code before}, with what each counts
     *                  on top of its value, by UUID.
     */
    public static Map<UUID, Map<String, Long>> withResets(
        Map<UUID, Map<String, StatReset>> resetting,
        Map<UUID, Map<String, Integer>> before,
        Map<UUID, Map<String, Long>> resets
    ) {
        final var updated = new HashMap<UUID, Map<String, Long>>(resets);
        resetting.forEach((player, stats) -> {
            final var was = before.getOrDefault(player, Map.of());
            final var reset = new HashMap<>(resets.getOrDefault(player, Map.of()));
            // What each has counted is never below 0, as `since` doesn't count it below 0 either
            stats.forEach((name, stat) -> reset.put(
                name,
                Math.max(0, change(stat.from(), was.getOrDefault(name, 0), reset.get(name))) - stat.to()
            ));
            updated.put(player, Map.copyOf(reset));
        });
        return Map.copyOf(updated);
    }
}
