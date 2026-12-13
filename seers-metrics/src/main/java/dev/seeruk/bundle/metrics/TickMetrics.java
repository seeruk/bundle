package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.core.metrics.GaugeWithCallback;
import io.prometheus.metrics.core.metrics.Histogram;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.Unit;

import java.util.function.LongSupplier;

/**
 * Metrics for how long ticks take, whether they start on time, and whether the server's still
 * ticking at all. There's no metric for TPS, as it's the rate of ticks being recorded.
 */
final class TickMetrics {
    // These are closest together around 50ms, as that's how long a tick has before the next is due
    private static final double[] BUCKETS = {
        0.001, 0.0025, 0.005, 0.01, 0.015, 0.02, 0.025, 0.03, 0.035, 0.04, 0.045, 0.05, 0.06, 0.075, 0.1, 0.15, 0.25,
        0.5, 1, 2.5, 5, 10, 30
    };

    private final LongSupplier nanoTime;
    private final Histogram durations;
    private final Histogram delays;

    // The loop that's happening now, or the last one if the server's waiting for the next
    private int tickCountAtStart;
    private long lateNanos;

    // Read by scrapes, on their own threads
    private volatile long loopStart;
    private volatile boolean paused;

    /**
     * @param registry Where the metrics are registered.
     * @param nanoTime The current time, in nanoseconds, e.g. {@link System#nanoTime()}.
     */
    TickMetrics(PrometheusRegistry registry, LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        this.loopStart = nanoTime.getAsLong();

        this.durations = Histogram.builder()
            .name("minecraft_tick_duration_seconds")
            .help("How long ticks took, including handling players' packets")
            .unit(Unit.SECONDS)
            .classicOnly()
            .classicUpperBounds(BUCKETS)
            .register(registry);
        this.delays = Histogram.builder()
            .name("minecraft_tick_delay_seconds")
            .help("How long after they were due ticks started")
            .unit(Unit.SECONDS)
            .classicOnly()
            .classicUpperBounds(BUCKETS)
            .register(registry);
        GaugeWithCallback.builder()
            .name("minecraft_last_tick_age_seconds")
            .help("How long ago the server last started a tick, or checked whether to while paused")
            .unit(Unit.SECONDS)
            .callback(callback -> callback.call(Unit.nanosToSeconds(nanosSinceLoopStart())))
            .register(registry);
        GaugeWithCallback.builder()
            .name("minecraft_paused")
            .help("Whether the server's paused, i.e. it's running but not ticking, as nobody's online")
            .callback(callback -> callback.call(paused ? 1 : 0))
            .register(registry);
    }

    /**
     * Notes that the server's started going round its loop, so how long the tick takes can be
     * recorded when it ends.
     *
     * @param tickCount How many ticks there have been so far.
     * @param lateNanos How long after it was due the tick is starting.
     */
    void recordStart(int tickCount, long lateNanos) {
        this.tickCountAtStart = tickCount;
        this.lateNanos = lateNanos;
        this.loopStart = nanoTime.getAsLong();
    }

    /**
     * Records the tick that's just ended, or that the server's paused if it didn't tick.
     *
     * @param tickCount How many ticks there have been so far, including the one that's just ended.
     */
    void recordEnd(int tickCount) {
        paused = tickCount == tickCountAtStart;
        if (paused) {
            return;
        }

        durations.observe(Unit.nanosToSeconds(nanosSinceLoopStart()));
        delays.observe(Unit.nanosToSeconds(lateNanos));
    }

    private long nanosSinceLoopStart() {
        // Read before the time, so this can't be negative if a loop starts in between
        final var start = loopStart;
        return nanoTime.getAsLong() - start;
    }
}
