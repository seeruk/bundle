package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.core.tick.RetriedWork;
import io.prometheus.metrics.core.metrics.GaugeWithCallback;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import io.prometheus.metrics.model.snapshots.Unit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.OptionalLong;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static dev.seeruk.bundle.metrics.SeersMetrics.LOGGER;

/**
 * Metrics for how much space the world takes up, and how much is left for it.
 */
final class WorldFileMetrics {
    private static final long MINUTES_BETWEEN_MEASURES = 10;

    private WorldFileMetrics() {}

    /**
     * Registers the metrics, and starts measuring the world's folder every so often, on a thread of
     * its own, as a big world can take a while.
     */
    static void start(PrometheusRegistry registry, Path world) {
        GaugeWithCallback.builder()
            .name("minecraft_world_disk_free_bytes")
            .help("How much space is left on the disk the world's on")
            .unit(Unit.BYTES)
            .callback(callback -> reportFreeSpace(world, callback))
            .register(registry);
        // Empty until it's first been measured, so it isn't shown as 0
        final var size = new AtomicReference<>(OptionalLong.empty());
        GaugeWithCallback.builder()
            .name("minecraft_world_size_bytes")
            .help("How much space the world's files take up, measured every 10 minutes")
            .unit(Unit.BYTES)
            .callback(callback -> size.get().ifPresent(callback::call))
            .register(registry);

        final var measuring = new RetriedWork(LOGGER, "Measuring the world's size");
        final var thread = Thread.ofPlatform().name("Seer's Metrics world size").daemon().factory();
        Executors.newSingleThreadScheduledExecutor(thread).scheduleWithFixedDelay(
            () -> measuring.run(() -> size.set(OptionalLong.of(size(world)))),
            0,
            MINUTES_BETWEEN_MEASURES,
            TimeUnit.MINUTES
        );
    }

    /**
     * Adds up the sizes of every file in the folder, and the folders in it. Files that can't be
     * read are left out, as the server can delete one (e.g. a temporary file) at any time.
     */
    static long size(Path folder) {
        final var total = new AtomicLong();
        try {
            Files.walkFileTree(
                folder, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                        total.addAndGet(attributes.size());
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException e) {
                        return FileVisitResult.CONTINUE;
                    }
                }
            );
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return total.get();
    }

    private static void reportFreeSpace(Path world, GaugeWithCallback.Callback callback) {
        try {
            callback.call(Files.getFileStore(world).getUsableSpace());
        } catch (IOException e) {
            // Left out of this scrape, rather than failing the rest of it
            LOGGER.debug("Couldn't check how much disk space is left", e);
        }
    }
}
