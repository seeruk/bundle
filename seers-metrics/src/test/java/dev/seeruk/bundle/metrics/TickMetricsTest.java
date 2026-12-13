package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class TickMetricsTest {
    private final PrometheusRegistry registry = new PrometheusRegistry();
    private final AtomicLong now = new AtomicLong();
    private final TickMetrics ticks = new TickMetrics(registry, now::get);

    @Test
    void recordsHowLongTicksTakeAndHowLateTheyStart() {
        ticks.recordStart(0, Duration.ofMillis(10).toNanos());
        pass(Duration.ofMillis(250));
        ticks.recordEnd(1);

        assertScraped("minecraft_tick_duration_seconds_count 1");
        assertScraped("minecraft_tick_duration_seconds_sum 0.25");
        assertScraped("minecraft_tick_delay_seconds_count 1");
        assertScraped("minecraft_tick_delay_seconds_sum 0.01");
    }

    @Test
    void isPausedAndRecordsNoTickWhenTheServerDoesntTick() {
        ticks.recordStart(5, 0);
        pass(Duration.ofMillis(1));
        ticks.recordEnd(5);

        assertScraped("minecraft_paused 1.0");
        assertScraped("minecraft_tick_duration_seconds_count 0");
        assertScraped("minecraft_tick_delay_seconds_count 0");
    }

    @Test
    void isntPausedOnceTheServerTicksAgain() {
        ticks.recordStart(5, 0);
        ticks.recordEnd(5);
        ticks.recordStart(5, 0);
        ticks.recordEnd(6);

        assertScraped("minecraft_paused 0.0");
    }

    @Test
    void lastTickKeepsGettingOlderWhileTheServersStuckInIt() {
        ticks.recordStart(0, 0);
        pass(Duration.ofSeconds(30));

        assertScraped("minecraft_last_tick_age_seconds 30.0");
    }

    private void pass(Duration time) {
        now.addAndGet(time.toNanos());
    }

    private void assertScraped(String line) {
        final var lines = Scrapes.lines(registry);
        assertTrue(lines.contains(line), () -> "Expected " + line + " in:\n" + String.join("\n", lines));
    }
}
