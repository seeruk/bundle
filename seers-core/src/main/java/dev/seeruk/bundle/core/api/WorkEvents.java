package dev.seeruk.bundle.core.api;

import dev.seeruk.bundle.core.tick.RetriedWork;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import java.time.Duration;

/**
 * Events for the work mods do regularly, with {@link RetriedWork}.
 */
public final class WorkEvents {
    /**
     * Fired each time some work has been done, or has failed. It's fired on the thread that did the
     * work, which might not be the server's.
     */
    public static final Event<Ran> RAN = EventFactory.createArrayBacked(
        Ran.class,
        (listeners) -> run -> {
            for (Ran listener : listeners) {
                listener.onRan(run);
            }
        }
    );

    private WorkEvents() {}

    /**
     * Some work that's been done, or has failed.
     *
     * @param mod    The ID of the mod the work is for.
     * @param name   The work's name, e.g. "issue check".
     * @param took   How long it took, whether or not it failed.
     * @param failed Whether it failed.
     */
    public record Run(String mod, String name, Duration took, boolean failed) {}

    @FunctionalInterface
    public interface Ran {
        void onRan(Run run);
    }
}
