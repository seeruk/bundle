package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.exporter.httpserver.HTTPServer;
import io.prometheus.metrics.model.registry.PrometheusRegistry;

import java.io.IOException;
import java.util.Optional;

import static dev.seeruk.bundle.metrics.SeersMetrics.LOGGER;

/**
 * Serves metrics over HTTP, for Prometheus, or anything compatible with it, to scrape.
 */
final class MetricsEndpoint {
    private final PrometheusRegistry registry;
    private Optional<HTTPServer> http = Optional.empty();

    MetricsEndpoint(PrometheusRegistry registry) {
        this.registry = registry;
    }

    /**
     * Starts serving the metrics. If it can't (e.g. because something else is using the port), it
     * logs why, as the game can run without them.
     */
    void start(MetricsConfig config) {
        try {
            http = Optional.of(HTTPServer.builder()
                .hostname(config.host())
                .port(config.port())
                .registry(registry)
                .buildAndStart());
            LOGGER.info("Serving metrics on http://{}:{}/metrics", config.host(), config.port());
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Couldn't serve metrics on {}:{}", config.host(), config.port(), e);
        }
    }

    void stop() {
        http.ifPresent(HTTPServer::close);
        http = Optional.empty();
    }
}
