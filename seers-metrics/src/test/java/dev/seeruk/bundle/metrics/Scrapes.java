package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.expositionformats.PrometheusTextFormatWriter;
import io.prometheus.metrics.model.registry.PrometheusRegistry;

import java.util.List;

/**
 * Reads metrics in tests, as they're written when they're scraped.
 */
final class Scrapes {
    private Scrapes() {}

    /**
     * Returns every line of the registry's metrics, e.g. {@code minecraft_paused 0.0}.
     */
    static List<String> lines(PrometheusRegistry registry) {
        return PrometheusTextFormatWriter.create().toDebugString(registry.scrape()).lines().toList();
    }
}
