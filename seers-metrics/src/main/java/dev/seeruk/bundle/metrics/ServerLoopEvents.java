package dev.seeruk.bundle.metrics;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.MinecraftServer;

/**
 * Events about the server's main loop, fired from Metrics' mixins. Unlike Fabric's tick events,
 * they include handling players' packets, and are still fired while the server's paused, when the
 * loop keeps going round without ticking.
 */
public final class ServerLoopEvents {
    /**
     * Fired when the server starts going round its loop, before it ticks.
     */
    public static final Event<Start> START = EventFactory.createArrayBacked(
        Start.class,
        listeners -> (server, lateNanos) -> {
            for (final var listener : listeners) {
                listener.onStart(server, lateNanos);
            }
        }
    );

    /**
     * Fired after the server has ticked, or hasn't because it's paused, and before it waits for the
     * next tick.
     */
    public static final Event<End> END = EventFactory.createArrayBacked(
        End.class,
        listeners -> server -> {
            for (final var listener : listeners) {
                listener.onEnd(server);
            }
        }
    );

    private ServerLoopEvents() {}

    @FunctionalInterface
    public interface Start {
        /**
         * @param server    The server.
         * @param lateNanos How long after it was due the tick is starting, or 0 if the server's
         *                  sprinting, as those ticks aren't due at any particular time.
         */
        void onStart(MinecraftServer server, long lateNanos);
    }

    @FunctionalInterface
    public interface End {
        void onEnd(MinecraftServer server);
    }
}
