package dev.seeruk.bundle.core.tick;

import dev.seeruk.bundle.core.api.WorkEvents;
import org.slf4j.Logger;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Work that's done regularly (e.g. a check every second), and is tried again when it's next due if
 * it fails, rather than crashing the server. Only the first failure is logged until the work
 * succeeds again, so a failure that repeats doesn't fill the log. It must only be used on one
 * thread, e.g. the server thread.
 */
public final class RetriedWork {
    private final Logger logger;
    private final String name;
    private boolean failing;

    /**
     * @param logger Where failures are logged. It must be the mod's logger, named by the mod's ID.
     * @param name   The work's name, which must read well after "The", e.g. "issue check".
     */
    public RetriedWork(Logger logger, String name) {
        this.logger = logger;
        this.name = name;
    }

    /**
     * Does the work. A failure is logged if it's the first since the work last succeeded, as is the
     * work succeeding again after a failure. {@link WorkEvents#RAN} is fired either way.
     */
    public void run(Runnable work) {
        run(() -> {
            work.run();
            return null;
        }, null);
    }

    /**
     * Does the work, returning what it returns, or {@code fallback} if it fails. A failure is
     * logged if it's the first since the work last succeeded, as is the work succeeding again after
     * a failure. {@link WorkEvents#RAN} is fired either way.
     */
    public <T> T run(Supplier<T> work, T fallback) {
        final var start = System.nanoTime();
        final T result;
        try {
            result = work.get();
        } catch (RuntimeException e) {
            if (!failing) {
                failing = true;
                logger.error(
                    "The {} failed. It'll be tried again when it's next due, but not logged again until it works",
                    name,
                    e
                );
            }
            fireRan(start, true);
            return fallback;
        }

        if (failing) {
            failing = false;
            logger.info("The {} works again", name);
        }
        fireRan(start, false);
        return result;
    }

    private void fireRan(long start, boolean failed) {
        final var took = Duration.ofNanos(System.nanoTime() - start);
        WorkEvents.RAN.invoker().onRan(new WorkEvents.Run(logger.getName(), name, took, failed));
    }
}
