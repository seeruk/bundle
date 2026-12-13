package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.discord.api.DiscordStatus;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DiscordMetricsTest {
    private final PrometheusRegistry registry = new PrometheusRegistry();

    @Test
    void showsTheBotsStatus() {
        DiscordMetrics.register(registry, () -> Optional.of(new DiscordStatus(true, 3)));

        final var lines = Scrapes.lines(registry);
        assertTrue(lines.contains("seers_discord_connected 1.0"), lines::toString);
        assertTrue(lines.contains("seers_discord_unsent_messages_total 3.0"), lines::toString);
    }

    @Test
    void showsNothingWhenTheBotIsntRunning() {
        DiscordMetrics.register(registry, Optional::empty);

        assertEquals(List.of(), Scrapes.lines(registry));
    }
}
