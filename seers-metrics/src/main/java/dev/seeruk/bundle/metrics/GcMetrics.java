package dev.seeruk.bundle.metrics;

import com.sun.management.GarbageCollectionNotificationInfo;
import io.prometheus.metrics.core.metrics.Counter;
import io.prometheus.metrics.core.metrics.GaugeWithCallback;
import io.prometheus.metrics.core.metrics.Histogram;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.Unit;

import javax.management.Notification;
import javax.management.NotificationEmitter;
import javax.management.openmbean.CompositeData;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Metrics for garbage collection that the Prometheus library doesn't have: how long it's paused
 * everything for, and how much heap it's left in use. The library only has the total time each
 * collector has taken, which can't show one long pause, and for some collectors includes work
 * that's done alongside the game.
 *
 * <p>Java gives these times in whole milliseconds, so shorter pauses (e.g. all of ZGC's) are
 * recorded as 0.
 */
final class GcMetrics {
    // ZGC and Shenandoah report each collection as a whole, as well as the pauses in it. Every
    // other action is a pause, for every collector.
    private static final String CYCLE_ACTION = "end of GC cycle";
    // G1 also pauses partway through its work alongside the game, without collecting new objects
    private static final String G1_CONCURRENT_ACTION = "end of concurrent GC pause";

    private final Histogram pauses;
    private final Counter causes;
    private final Set<String> heapPools;

    // Read by scrapes, on their own threads
    private volatile OptionalLong heapAfterGc = OptionalLong.empty();

    GcMetrics(PrometheusRegistry registry) {
        this.pauses = Histogram.builder()
            .name("jvm_gc_pause_seconds")
            .help("How long garbage collection paused everything for, to the millisecond")
            .unit(Unit.SECONDS)
            .labelNames("gc")
            .classicOnly()
            .classicUpperBounds(0.001, 0.0025, 0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10)
            .register(registry);
        this.causes = Counter.builder()
            .name("jvm_gc_pauses_total")
            .help("How many times garbage collection has paused everything, and why")
            .labelNames("gc", "cause")
            .register(registry);
        GaugeWithCallback.builder()
            .name("jvm_heap_after_gc_bytes")
            .help("How much heap was still in use after the last garbage collection")
            .unit(Unit.BYTES)
            .callback(callback -> heapAfterGc.ifPresent(callback::call))
            .register(registry);

        this.heapPools = ManagementFactory.getMemoryPoolMXBeans().stream()
            .filter(pool -> pool.getType() == MemoryType.HEAP)
            .map(MemoryPoolMXBean::getName)
            .collect(Collectors.toSet());
    }

    /**
     * Starts recording collections, from every garbage collector that Java's using.
     */
    void start() {
        for (final var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            // Starts at 0, as rates can't include the first pause if there's nothing before it
            pauses.initLabelValues(collector.getName());
            if (collector instanceof NotificationEmitter emitter) {
                emitter.addNotificationListener((notification, _) -> record(notification), null, null);
            }
        }
    }

    private void record(Notification notification) {
        if (!notification.getType().equals(GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION)) {
            return;
        }

        final var info = GarbageCollectionNotificationInfo.from((CompositeData) notification.getUserData());
        recordPause(info.getGcName(), info.getGcAction(), info.getGcCause(), info.getGcInfo().getDuration());
        recordHeap(info.getGcAction(), info.getGcInfo().getMemoryUsageAfterGc());
    }

    /**
     * Records a pause, unless it's a whole collection rather than a pause.
     *
     * @param collector The garbage collector's name.
     * @param action    What the garbage collector did, as Java describes it.
     * @param cause     Why the garbage collector ran.
     * @param millis    How long it took.
     */
    void recordPause(String collector, String action, String cause, long millis) {
        if (!action.equals(CYCLE_ACTION)) {
            pauses.labelValues(collector).observe(Unit.millisToSeconds(millis));
            causes.labelValues(collector, cause).inc();
        }
    }

    /**
     * Records how much heap is still in use, unless it includes new objects that haven't been
     * collected yet.
     *
     * @param action What the garbage collector did, as Java describes it.
     * @param usages How much of each memory pool is in use, by the pool's name.
     */
    void recordHeap(String action, Map<String, MemoryUsage> usages) {
        if (action.equals(G1_CONCURRENT_ACTION)) {
            return;
        }

        final var used = usages.entrySet().stream()
            .filter(usage -> heapPools.contains(usage.getKey()))
            .mapToLong(usage -> usage.getValue().getUsed())
            .sum();
        // ZGC and Shenandoah only say how much is in use for whole collections, and 0 for pauses
        if (used > 0) {
            heapAfterGc = OptionalLong.of(used);
        }
    }
}
