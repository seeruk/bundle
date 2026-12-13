package dev.seeruk.bundle.metrics;

import net.fabricmc.api.ModInitializer;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared helpers for Metrics' GameTests. Starts counting the server's loops when the game starts.
 */
public final class MetricsFixtures implements ModInitializer {
    private static final AtomicInteger LOOPS_STARTED = new AtomicInteger();
    private static final AtomicInteger LOOPS_ENDED = new AtomicInteger();

    @Override
    public void onInitialize() {
        ServerLoopEvents.START.register((server, lateNanos) -> LOOPS_STARTED.incrementAndGet());
        ServerLoopEvents.END.register(server -> LOOPS_ENDED.incrementAndGet());
    }

    public static int loopsStarted() {
        return LOOPS_STARTED.get();
    }

    public static int loopsEnded() {
        return LOOPS_ENDED.get();
    }
}
