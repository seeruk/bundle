package dev.seeruk.bundle.metrics;

import com.sun.management.ThreadMXBean;
import io.prometheus.metrics.core.metrics.CounterWithCallback;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.Unit;

import java.lang.management.ManagementFactory;

/**
 * Metrics for the memory that's allocated to new objects. The Prometheus library has one too, but
 * works it out from garbage collections, which only comes out right for some collectors.
 */
final class AllocationMetrics {
    private AllocationMetrics() {}

    static void register(PrometheusRegistry registry) {
        final var threads = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);

        CounterWithCallback.builder()
            .name("jvm_allocated_bytes_total")
            .help("How much memory has been allocated to new objects, including ones that are gone now")
            .unit(Unit.BYTES)
            .callback(callback -> reportAllocated(threads, callback))
            .register(registry);
    }

    private static void reportAllocated(ThreadMXBean threads, CounterWithCallback.Callback callback) {
        final var allocated = threads.getTotalThreadAllocatedBytes();
        // Negative if Java's been told not to measure it
        if (allocated >= 0) {
            callback.call(allocated);
        }
    }
}
