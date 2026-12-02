package dev.seeruk.bundle.core.tick;

import org.slf4j.Logger;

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
     * @param logger Where failures are logged, e.g. the mod's logger.
     * @param name   The work's name, which must read as the start of a sentence, e.g.
     *               {@code The issue check}.
     */
    public RetriedWork(Logger logger, String name) {
        this.logger = logger;
        this.name = name;
    }

    /**
     * Does the work. A failure is logged if it's the first since the work last succeeded, as is the
     * work succeeding again after a failure.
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
     * a failure.
     */
    public <T> T run(Supplier<T> work, T fallback) {
        final T result;
        try {
            result = work.get();
        } catch (RuntimeException e) {
            if (!failing) {
                failing = true;
                logger.error(
                    "{} failed. It'll be tried again when it's next due, but not logged again until it works",
                    name,
                    e
                );
            }
            return fallback;
        }

        if (failing) {
            failing = false;
            logger.info("{} works again", name);
        }
        return result;
    }
}
