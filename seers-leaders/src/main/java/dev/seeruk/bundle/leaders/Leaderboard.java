package dev.seeruk.bundle.leaders;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Utilities for ranking players on a category's leaderboard.
 */
public final class Leaderboard {
    private Leaderboard() {}

    /**
     * Who is on a leaderboard, and their total. Their rank is where they are in the ranked list, so
     * it isn't kept here. Compare with {@link Seat}, which is the place itself, whoever holds it.
     *
     * @param player Who holds the rank.
     * @param value  Their total.
     */
    public record Standing(UUID player, long value) {
        public static final Codec<Standing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Standing::player),
            Codec.LONG.fieldOf("value").forGetter(Standing::value)
        ).apply(instance, Standing::new));
    }

    /**
     * Ranks players from highest total to lowest, leaving out anyone on zero. Players on the same
     * total keep their order from {@code previous}, so a tie never takes a rank from its holder.
     * Anyone else tied is ordered by UUID, so ranks don't change between refreshes.
     *
     * @param totals   Each player's total.
     * @param previous Players in the order they were last ranked.
     */
    public static List<Standing> rank(Map<UUID, Long> totals, List<UUID> previous) {
        final var ranks = new HashMap<UUID, Integer>();
        for (var index = 0; index < previous.size(); index++) {
            ranks.putIfAbsent(previous.get(index), index);
        }

        return totals.entrySet().stream()
            .filter(entry -> entry.getValue() > 0)
            .map(entry -> new Standing(entry.getKey(), entry.getValue()))
            .sorted(Comparator.comparingLong(Standing::value).reversed()
                .thenComparingInt(standing -> ranks.getOrDefault(standing.player(), Integer.MAX_VALUE))
                .thenComparing(Standing::player))
            .toList();
    }
}
