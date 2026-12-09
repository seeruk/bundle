package dev.seeruk.bundle.core.api;

import dev.seeruk.bundle.core.stats.AllPlayerStats;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.UUID;

import static dev.seeruk.bundle.core.SeersCore.LOGGER;

/**
 * Events for players' stats, which Vanilla and Fabric don't have events for.
 */
public final class StatEvents {
    /**
     * Fired as players' stats are reset, i.e. go down, with what each was before and after. That's
     * a Vanilla stat set lower (e.g. {@code minecraft.custom:minecraft.time_since_death}, when the
     * player dies), or a scoreboard score set lower, or about to be removed, which counts as going
     * down to 0. Scores are removed with their objective, or on their own (e.g. with
     * {@code /scoreboard players reset}). It isn't fired for score holders that aren't players. A
     * listener that fails is logged, rather than stopping the others, or the reset.
     */
    public static final Event<StatsResetting> STATS_RESETTING = EventFactory.createArrayBacked(
        StatsResetting.class,
        (listeners) -> (server, resets) -> {
            for (StatsResetting listener : listeners) {
                try {
                    listener.onStatsResetting(server, resets);
                } catch (RuntimeException e) {
                    LOGGER.error("A stat reset listener failed, so it may not have kept what the stats counted", e);
                }
            }
        }
    );

    private StatEvents() {}

    @FunctionalInterface
    public interface StatsResetting {
        /**
         * @param server The server the players are on, or were last on.
         * @param resets The stats being reset, by each player's UUID, named like
         *               {@link AllPlayerStats#read} names them.
         */
        void onStatsResetting(MinecraftServer server, Map<UUID, Map<String, StatReset>> resets);
    }

    /**
     * A stat that's being reset, i.e. going down.
     *
     * @param from The stat's value before.
     * @param to   Its value after, which is 0 if it's a score being removed.
     */
    public record StatReset(int from, int to) {}
}
