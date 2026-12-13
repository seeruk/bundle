package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.core.api.WorkEvents;
import io.prometheus.metrics.core.metrics.Gauge;
import io.prometheus.metrics.core.metrics.Histogram;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.Unit;

/**
 * Metrics for the work that Seer's mods do regularly.
 */
final class WorkMetrics {
    private static final String ID_PREFIX = "seers-";

    private final Histogram durations;
    private final Gauge failing;

    WorkMetrics(PrometheusRegistry registry) {
        this.durations = Histogram.builder()
            .name("seers_work_duration_seconds")
            .help("How long the mods' regular work took each time, whether or not it failed")
            .unit(Unit.SECONDS)
            .labelNames("mod", "name")
            .classicOnly()
            .classicUpperBounds(
                0.0001, 0.00025, 0.0005, 0.001, 0.0025, 0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10, 30
            )
            .register(registry);
        this.failing = Gauge.builder()
            .name("seers_work_failing")
            .help("Whether the mods' regular work failed the last time it was done")
            .labelNames("mod", "name")
            .register(registry);
    }

    void record(WorkEvents.Run run) {
        final var mod = shortName(run.mod());
        durations.labelValues(mod, run.name()).observe(Unit.nanosToSeconds(run.took().toNanos()));
        failing.labelValues(mod, run.name()).set(run.failed() ? 1 : 0);
    }

    // The metrics' names already start with "seers", so the mod's doesn't need to
    private static String shortName(String mod) {
        return mod.startsWith(ID_PREFIX) ? mod.substring(ID_PREFIX.length()) : mod;
    }
}
