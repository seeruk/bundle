package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class GcMetricsTest {
    private final PrometheusRegistry registry = new PrometheusRegistry();
    private final GcMetrics gc = new GcMetrics(registry);

    // What each collector in Java 25 reports
    @ParameterizedTest
    @CsvSource({
        "G1 Young Generation, end of minor GC",
        "G1 Old Generation, end of major GC",
        "G1 Concurrent GC, end of concurrent GC pause",
        "ZGC Minor Pauses, end of GC pause",
        "Shenandoah Pauses, Final Mark",
        "PS MarkSweep, end of major GC",
        "Copy, end of minor GC",
    })
    void recordsPausesAndTheirCauses(String collector, String action) {
        gc.recordPause(collector, action, "Allocation Rate", 250);

        final var lines = Scrapes.lines(registry);
        assertTrue(lines.contains("jvm_gc_pause_seconds_sum{gc=\"%s\"} 0.25".formatted(collector)));
        assertTrue(lines.contains(
            "jvm_gc_pauses_total{cause=\"Allocation Rate\",gc=\"%s\"} 1.0".formatted(collector)
        ));
    }

    @ParameterizedTest
    @CsvSource({"ZGC Major Cycles", "Shenandoah Cycles"})
    void doesntRecordWholeCollectionsAsPauses(String collector) {
        gc.recordPause(collector, "end of GC cycle", "Allocation Rate", 250);

        assertFalse(isAnyScraped("jvm_gc_pause"));
    }

    @Test
    void recordsHeapOnlyOnceNewObjectsAreCollected() {
        final var pool = ManagementFactory.getMemoryPoolMXBeans().stream()
            .filter(candidate -> candidate.getType() == MemoryType.HEAP)
            .findFirst()
            .orElseThrow()
            .getName();

        gc.recordHeap("end of minor GC", Map.of(pool, new MemoryUsage(0, 1000, 5000, 5000)));
        gc.recordHeap("end of concurrent GC pause", Map.of(pool, new MemoryUsage(0, 3000, 5000, 5000)));

        assertTrue(isAnyScraped("jvm_heap_after_gc_bytes 1000.0"));
    }

    @Test
    @Timeout(30)
    void recordsPausesAndHeapInUseFromJava() throws InterruptedException {
        gc.start();
        System.gc();

        // Java says when it's collected garbage on a thread of its own, so that can be a bit later
        while (!isAnyScraped("jvm_gc_pauses_total{") || !isAnyScraped("jvm_heap_after_gc_bytes ")) {
            Thread.sleep(10);
        }
    }

    @Test
    void hasEveryCollectorsPausesFromTheStart() {
        gc.start();

        for (final var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            assertTrue(isAnyScraped("jvm_gc_pause_seconds_count{gc=\"%s\"}".formatted(collector.getName())));
        }
    }

    private boolean isAnyScraped(String start) {
        return Scrapes.lines(registry).stream().anyMatch(line -> line.startsWith(start));
    }
}
