package dev.seeruk.bundle.metrics;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.MinecraftServer;

import java.time.Duration;

/**
 * Events about the world being saved, fired from Metrics' mixins. Unlike Fabric's save events, they
 * include saving players.
 */
public final class WorldSaveEvents {
    /**
     * Fired each time the whole world has been saved (e.g. by an autosave or a command), except as
     * the server stops.
     */
    public static final Event<Saved> SAVED = EventFactory.createArrayBacked(
        Saved.class,
        listeners -> (server, took) -> {
            for (final var listener : listeners) {
                listener.onSaved(server, took);
            }
        }
    );

    private WorldSaveEvents() {}

    @FunctionalInterface
    public interface Saved {
        /**
         * @param server The server whose world was saved.
         * @param took   How long the server was held up by it. Some files can still be being
         *               written after that, on other threads.
         */
        void onSaved(MinecraftServer server, Duration took);
    }
}
