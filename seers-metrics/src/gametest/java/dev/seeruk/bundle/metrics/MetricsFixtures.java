package dev.seeruk.bundle.metrics;

import net.fabricmc.api.ModInitializer;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared helpers for Metrics' GameTests. Counts the server's loops and saves from when the game
 * starts, so tests can check how many there have been.
 */
public final class MetricsFixtures implements ModInitializer {
    private static final AtomicInteger LOOPS_STARTED = new AtomicInteger();
    private static final AtomicInteger LOOPS_ENDED = new AtomicInteger();
    private static final AtomicInteger SAVES = new AtomicInteger();

    @Override
    public void onInitialize() {
        ServerLoopEvents.START.register((server, lateNanos) -> LOOPS_STARTED.incrementAndGet());
        ServerLoopEvents.END.register(server -> LOOPS_ENDED.incrementAndGet());
        WorldSaveEvents.SAVED.register((server, took) -> SAVES.incrementAndGet());
    }

    public static int loopsStarted() {
        return LOOPS_STARTED.get();
    }

    public static int loopsEnded() {
        return LOOPS_ENDED.get();
    }

    public static int saves() {
        return SAVES.get();
    }
}
