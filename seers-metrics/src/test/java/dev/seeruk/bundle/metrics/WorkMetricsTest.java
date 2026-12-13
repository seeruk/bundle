package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.core.api.WorkEvents;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class WorkMetricsTest {
    private final PrometheusRegistry registry = new PrometheusRegistry();
    private final WorkMetrics work = new WorkMetrics(registry);

    @Test
    void recordsHowLongEachKindOfWorkTakes() {
        work.record(run("issue check", false));
        work.record(run("issue check", true));
        work.record(run("night count", false));

        assertScraped("seers_work_duration_seconds_count{mod=\"digest\",name=\"issue check\"} 2");
        assertScraped("seers_work_duration_seconds_sum{mod=\"digest\",name=\"issue check\"} 0.5");
        assertScraped("seers_work_duration_seconds_count{mod=\"digest\",name=\"night count\"} 1");
    }

    @Test
    void isFailingOnlyUntilTheWorkSucceeds() {
        work.record(run("issue check", true));
        assertScraped("seers_work_failing{mod=\"digest\",name=\"issue check\"} 1.0");

        work.record(run("issue check", false));
        assertScraped("seers_work_failing{mod=\"digest\",name=\"issue check\"} 0.0");
    }

    private static WorkEvents.Run run(String name, boolean failed) {
        return new WorkEvents.Run("seers-digest", name, Duration.ofMillis(250), failed);
    }

    private void assertScraped(String line) {
        final var lines = Scrapes.lines(registry);
        assertTrue(lines.contains(line), () -> "Expected " + line + " in:\n" + String.join("\n", lines));
    }
}
