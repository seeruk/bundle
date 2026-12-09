package dev.seeruk.bundle.disposal;

import dev.seeruk.bundle.core.stats.ScoreboardStat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static dev.seeruk.bundle.disposal.SeersDisposal.MOD_ID;

/**
 * Keeps per-player disposal statistics in Vanilla scoreboard objectives
 * (see {@link ScoreboardStat}).
 */
public final class DisposalStats {
    public static final String DISPOSED_OBJECTIVE = "items_disposed";

    /**
     * Total number of items each player has disposed of, including the items inside them.
     */
    static final ScoreboardStat DISPOSED = new ScoreboardStat(MOD_ID, DISPOSED_OBJECTIVE, "Items Disposed");

    private DisposalStats() {}

    /**
     * Creates any missing objectives. Safe to call more than once.
     */
    public static void ensureObjectives(MinecraftServer server) {
        DISPOSED.ensureObjective(server);
    }

    /**
     * Adds the disposed items, and the items inside them, to the player's score.
     */
    public static void recordDisposed(Player player, List<ItemStack> items) {
        DISPOSED.add(player, ItemCounts.count(items));
    }
}
