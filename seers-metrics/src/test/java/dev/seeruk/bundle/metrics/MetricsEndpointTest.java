package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MetricsEndpointTest {
    private static final String HOST = "127.0.0.1";

    private static final String TEXT = "text/plain;version=0.0.4";
    private static final String PROTOBUF =
        "application/vnd.google.protobuf;proto=io.prometheus.client.MetricFamily;encoding=delimited";

    private final PrometheusRegistry registry = new PrometheusRegistry();
    private final MetricsEndpoint endpoint = new MetricsEndpoint(registry);

    @AfterEach
    void stop() {
        endpoint.stop();
    }

    @Test
    void servesMetricsUntilItsStopped() throws IOException, InterruptedException {
        final var port = freePort();
        new TickMetrics(registry, () -> 0);

        endpoint.start(new MetricsConfig(HOST, port));
        final var response = scrape(port, TEXT);

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("minecraft_paused 0.0"));

        endpoint.stop();
        assertThrows(ConnectException.class, () -> scrape(port, TEXT));
    }

    // Prometheus can ask for Protobuf first, and the library fails if it has no support for that
    @Test
    void servesMetricsAsProtobufIfAsked() throws IOException, InterruptedException {
        final var port = freePort();
        new TickMetrics(registry, () -> 0);

        endpoint.start(new MetricsConfig(HOST, port));
        final var response = scrape(port, PROTOBUF + "," + TEXT + ";q=0.5");

        assertEquals(200, response.statusCode());
        final var type = response.headers().firstValue("Content-Type").orElseThrow();
        assertTrue(type.startsWith("application/vnd.google.protobuf"), type);
    }

    @Test
    void carriesOnWithoutServingIfThePortsTaken() throws IOException {
        try (final var taken = new ServerSocket(0, 1, InetAddress.getByName(HOST))) {
            assertDoesNotThrow(() -> endpoint.start(new MetricsConfig(HOST, taken.getLocalPort())));
        }
    }

    @Test
    void carriesOnWithoutServingIfTheHostDoesntExist() {
        assertDoesNotThrow(() -> endpoint.start(new MetricsConfig("not a host", 25590)));
    }

    private static int freePort() throws IOException {
        try (final var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static HttpResponse<String> scrape(int port, String accept) throws IOException, InterruptedException {
        final var request = HttpRequest.newBuilder(URI.create("http://%s:%d/metrics".formatted(HOST, port)))
            .header("Accept", accept)
            .build();
        try (final var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
