package dev.seeruk.bundle.metrics;

import io.prometheus.metrics.core.metrics.Counter;
import io.prometheus.metrics.core.metrics.GaugeWithCallback;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Metrics for what's in each dimension, e.g. its entities and chunks. Scrapes read them from the
 * latest snapshots, so they never wait for the server thread.
 */
final class LevelMetrics {
    private final Counter chunkLoads;

    private volatile List<LevelSnapshot> snapshots = List.of();

    LevelMetrics(PrometheusRegistry registry) {
        this.chunkLoads = Counter.builder()
            .name("minecraft_chunk_loads_total")
            .help("How many chunks have been loaded, and whether they were newly generated")
            .labelNames("dimension", "generated")
            .register(registry);

        GaugeWithCallback.builder()
            .name("minecraft_entities")
            .help("How many entities are loaded, including players")
            .labelNames("dimension", "type", "category")
            .callback(this::reportEntities)
            .register(registry);

        register(registry, "minecraft_players", "How many players are online", LevelSnapshot::players);
        register(
            registry,
            "minecraft_ticking_block_entities",
            "How many loaded block entities are ticking, e.g. hoppers and furnaces",
            LevelSnapshot::tickingBlockEntities
        );
        register(
            registry,
            "minecraft_loaded_chunks",
            "How many chunks are loaded",
            snapshot -> snapshot.chunks().loaded()
        );
        register(
            registry,
            "minecraft_ticking_chunks",
            "How many loaded chunks have their entities ticking",
            snapshot -> snapshot.chunks().ticking()
        );
        register(
            registry,
            "minecraft_waiting_chunks",
            "How many chunks are needed, but haven't finished being loaded or generated",
            snapshot -> snapshot.chunks().waiting()
        );
    }

    /**
     * Replaces the snapshots with what's in each dimension now.
     */
    void update(MinecraftServer server) {
        final var updated = new ArrayList<LevelSnapshot>();
        for (final var level : server.getAllLevels()) {
            updated.add(LevelSnapshot.of(level));
        }
        snapshots = List.copyOf(updated);
    }

    void recordChunkLoad(ServerLevel level, boolean generated) {
        chunkLoads.labelValues(level.dimension().identifier().toString(), String.valueOf(generated)).inc();
    }

    private void reportEntities(GaugeWithCallback.Callback callback) {
        for (final var snapshot : snapshots) {
            snapshot.entities().forEach((type, count) -> callback.call(
                count,
                snapshot.dimension(),
                EntityType.getKey(type).toString(),
                type.getCategory().getName()
            ));
        }
    }

    // Registers a metric with one value for each dimension
    private void register(PrometheusRegistry registry, String name, String help, ToIntFunction<LevelSnapshot> value) {
        GaugeWithCallback.builder()
            .name(name)
            .help(help)
            .labelNames("dimension")
            .callback(callback -> snapshots.forEach(snapshot ->
                callback.call(value.applyAsInt(snapshot), snapshot.dimension())))
            .register(registry);
    }
}
