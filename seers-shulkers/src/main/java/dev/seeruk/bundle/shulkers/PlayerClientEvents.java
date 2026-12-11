package dev.seeruk.bundle.shulkers;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;

/**
 * Events about what players' clients say they've done, fired on the server from this mod's mixins.
 */
public final class PlayerClientEvents {
    /**
     * Fired when a player's client says one of its ticks has ended. Everything it sends for a click
     * arrives before this, even if it's spread over several of the server's ticks.
     */
    public static final Event<TickEnded> TICK_ENDED = EventFactory.createArrayBacked(
        TickEnded.class,
        listeners -> player -> {
            for (final var listener : listeners) {
                listener.onTickEnded(player);
            }
        }
    );

    private PlayerClientEvents() {}

    @FunctionalInterface
    public interface TickEnded {
        /**
         * @param player The player whose client's tick ended.
         */
        void onTickEnded(ServerPlayer player);
    }
}
