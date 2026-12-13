package dev.seeruk.bundle.metrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.prometheus.metrics.instrumentation.jvm.JvmMetrics;
import io.prometheus.metrics.model.registry.Collector;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

public class DashboardsTest {
    private static final Pattern METRIC = Pattern.compile("\\b(?:minecraft|seers|jvm|process|system)_\\w+");
    // What's added to a metric's name for each of its values
    private static final Pattern SUFFIX = Pattern.compile("_(?:total|bucket|count|sum)$");

    /**
     * Keeps the names of the metrics registered with it, as scrapes leave out any without values.
     */
    private static final class NamesRegistry extends PrometheusRegistry {
        private final Set<String> names = new HashSet<>();

        @Override
        public void register(Collector collector) {
            super.register(collector);
            names.add(withoutSuffix(collector.getPrometheusName()));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"overview", "world", "mods", "jvm"})
    void onlyUsesMetricsThatExist(String name, @TempDir Path world) throws IOException {
        final var used = new HashSet<String>();
        collectMetrics(dashboard(name), used);
        assertFalse(used.isEmpty());

        used.removeAll(registeredNames(world));

        assertEquals(Set.of(), used, "Metrics that don't exist");
    }

    private static JsonObject dashboard(String name) throws IOException {
        final var file = Path.of(System.getProperty("seers.metrics.dashboards"), name + ".json");
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    // Finds the metrics in every query, wherever it is in the dashboard
    private static void collectMetrics(JsonElement element, Set<String> metrics) {
        if (element instanceof JsonArray array) {
            array.forEach(child -> collectMetrics(child, metrics));
        } else if (element instanceof JsonObject object) {
            object.asMap().forEach((key, child) -> {
                if (child.isJsonPrimitive() && (key.equals("expr") || key.equals("query"))) {
                    metrics.addAll(metricsIn(child.getAsString()));
                } else {
                    collectMetrics(child, metrics);
                }
            });
        }
    }

    private static Set<String> metricsIn(String query) {
        return METRIC.matcher(query).results()
            .map(MatchResult::group)
            .map(DashboardsTest::withoutSuffix)
            .collect(Collectors.toSet());
    }

    private static Set<String> registeredNames(Path world) {
        final var registry = new NamesRegistry();
        new TickMetrics(registry, System::nanoTime);
        new PlayerMetrics(registry);
        new LevelMetrics(registry);
        new SaveMetrics(registry);
        new WorkMetrics(registry);
        new AfkMetrics(registry);
        DiscordMetrics.register(registry, Optional::empty);
        AllocationMetrics.register(registry);
        new GcMetrics(registry);
        SystemMetrics.register(registry);
        WorldFileMetrics.start(registry, world);
        JvmMetrics.builder().register(registry);
        return registry.names;
    }

    private static String withoutSuffix(String name) {
        return SUFFIX.matcher(name).replaceFirst("");
    }
}
