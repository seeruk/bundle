package dev.seeruk.bundle.digest;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;

/**
 * Events about players' experience, fired from Digest's mixins.
 */
public final class ExperienceEvents {
    /**
     * Fired when a player picks up an experience orb, before any of it goes into repairing their
     * items (e.g. with Mending).
     */
    public static final Event<OrbPickedUp> ORB_PICKED_UP = EventFactory.createArrayBacked(
        OrbPickedUp.class,
        listeners -> (player, value) -> {
            for (final var listener : listeners) {
                listener.onOrbPickedUp(player, value);
            }
        }
    );

    private ExperienceEvents() {}

    @FunctionalInterface
    public interface OrbPickedUp {
        /**
         * @param player The player who picked up the orb.
         * @param value  How much experience the orb was worth.
         */
        void onOrbPickedUp(ServerPlayer player, int value);
    }
}
