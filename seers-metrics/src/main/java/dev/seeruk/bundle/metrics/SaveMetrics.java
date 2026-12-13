package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.core.metrics.Histogram;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.Unit;

import java.time.Duration;

/**
 * Metrics for saving the world.
 */
final class SaveMetrics {
    private final Histogram durations;

    SaveMetrics(PrometheusRegistry registry) {
        this.durations = Histogram.builder()
            .name("minecraft_save_duration_seconds")
            .help("How long saving the world held the server up, e.g. for an autosave")
            .unit(Unit.SECONDS)
            .classicOnly()
            .classicUpperBounds(0.001, 0.0025, 0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10, 30)
            .register(registry);
    }

    void record(Duration took) {
        durations.observe(Unit.nanosToSeconds(took.toNanos()));
    }
}
