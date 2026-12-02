package dev.seeruk.bundle.core.benchmark;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Made-up stats for many players, shaped like real ones, for benchmarks. They use real stats'
 * names (e.g. {@code minecraft.mined:minecraft.stone}), from Minecraft's registries, so stat
 * patterns match them as they would in game. Minecraft must be bootstrapped first.
 */
public final class SyntheticStats {
    // Stats most players have, which every synthetic player has
    private static final List<String> COMMON = List.of(
        "minecraft.custom:minecraft.play_time",
        "minecraft.custom:minecraft.walk_one_cm",
        "minecraft.custom:minecraft.sprint_one_cm",
        "minecraft.custom:minecraft.jump",
        "minecraft.custom:minecraft.deaths",
        "minecraft.custom:minecraft.leave_game"
    );

    private SyntheticStats() {}

    /**
     * Each player's stats, by UUID. The same arguments always give the same stats.
     *
     * @param players   How many players there are.
     * @param statsEach How many stats each player has. An active player has several hundred.
     * @param seed      Picks which stats each player has, and their values.
     */
    public static Map<UUID, Map<String, Integer>> players(int players, int statsEach, long seed) {
        final var names = names();
        final var random = new Random(seed);
        final var stats = new HashMap<UUID, Map<String, Integer>>();
        for (var index = 0; index < players; index++) {
            final var values = new HashMap<String, Integer>();
            COMMON.forEach(name -> values.put(name, random.nextInt(1, 1_000_000)));
            while (values.size() < statsEach) {
                values.put(names.get(random.nextInt(names.size())), random.nextInt(1, 10_000));
            }
            stats.put(new UUID(seed, index), values);
        }
        return stats;
    }

    /**
     * The stats as they'd be a while later, with every {@code nth} of each player's gone up by 5,
     * e.g. for what's changed since a period started.
     *
     * @param stats Each player's stats, as from {@link #players}.
     * @param nth   How many of each player's stats there are for each one that goes up.
     */
    public static Map<UUID, Map<String, Integer>> later(Map<UUID, Map<String, Integer>> stats, int nth) {
        final var later = new HashMap<UUID, Map<String, Integer>>();
        stats.forEach((player, values) -> {
            final var changed = new HashMap<>(values);
            var index = 0;
            for (final var name : values.keySet()) {
                if (index++ % nth == 0) {
                    changed.merge(name, 5, Integer::sum);
                }
            }
            later.put(player, changed);
        });
        return later;
    }

    // The name of every stat there is, as Vanilla names them for the scoreboard
    private static List<String> names() {
        final var names = new ArrayList<String>();
        add(names, "mined", BuiltInRegistries.BLOCK);
        for (final var type : List.of("crafted", "used", "broken", "picked_up", "dropped")) {
            add(names, type, BuiltInRegistries.ITEM);
        }
        add(names, "killed", BuiltInRegistries.ENTITY_TYPE);
        add(names, "killed_by", BuiltInRegistries.ENTITY_TYPE);
        add(names, "custom", BuiltInRegistries.CUSTOM_STAT);
        return names;
    }

    private static void add(List<String> names, String type, Registry<?> registry) {
        registry.keySet().forEach(id -> names.add("minecraft." + type + ":" + id.toString().replace(':', '.')));
    }
}
