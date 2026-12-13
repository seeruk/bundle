package dev.seeruk.bundle.metrics;

import com.sun.management.OperatingSystemMXBean;
import io.prometheus.metrics.core.metrics.GaugeWithCallback;
import io.prometheus.metrics.model.registry.PrometheusRegistry;

import java.lang.management.ManagementFactory;

/**
 * Metrics for the machine the server's on, rather than for the server itself.
 */
final class SystemMetrics {
    private SystemMetrics() {}

    static void register(PrometheusRegistry registry) {
        final var system = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);

        GaugeWithCallback.builder()
            .name("system_cpu_usage_ratio")
            .help("How much of the machine's CPU is in use, by everything on it, from 0 to 1")
            .callback(callback -> reportCpuUsage(system, callback))
            .register(registry);
        GaugeWithCallback.builder()
            .name("system_cpus")
            .help("How many CPU cores the server can use")
            .callback(callback -> callback.call(system.getAvailableProcessors()))
            .register(registry);
    }

    private static void reportCpuUsage(OperatingSystemMXBean system, GaugeWithCallback.Callback callback) {
        final var usage = system.getCpuLoad();
        // Negative (or NaN) if it isn't known, e.g. just after Java starts
        if (usage >= 0) {
            callback.call(usage);
        }
    }
}
