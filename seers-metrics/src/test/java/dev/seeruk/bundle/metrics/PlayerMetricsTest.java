package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

public class PlayerMetricsTest {
    private final PrometheusRegistry registry = new PrometheusRegistry();
    private final PlayerMetrics players = new PlayerMetrics(registry);

    @Test
    void recordsPingsOnceTheyreKnown() {
        players.recordPing(0);
        players.recordPing(250);

        final var lines = Scrapes.lines(registry);
        assertTrue(lines.contains("minecraft_player_ping_seconds_count 1"));
        assertTrue(lines.contains("minecraft_player_ping_seconds_sum 0.25"));
    }
}
