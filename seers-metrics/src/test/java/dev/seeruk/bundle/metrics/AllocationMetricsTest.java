package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class AllocationMetricsTest {
    private static final String METRIC = "jvm_allocated_bytes_total ";
    private static final int BYTES = 50_000_000;

    private final PrometheusRegistry registry = new PrometheusRegistry();

    @Test
    void countsMemoryAsItsAllocated() {
        AllocationMetrics.register(registry);

        final var before = allocated();
        final var bytes = new byte[BYTES];
        final var after = allocated();

        assertTrue(after - before >= bytes.length, () -> "Only went up by " + (after - before));
    }

    private double allocated() {
        return Scrapes.lines(registry).stream()
            .filter(line -> line.startsWith(METRIC))
            .mapToDouble(line -> Double.parseDouble(line.substring(METRIC.length())))
            .findFirst()
            .orElseThrow();
    }
}
