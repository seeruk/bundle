package dev.seeruk.bundle.resourcezones.reset;

import dev.seeruk.bundle.resourcezones.SeersResourceZones;
import dev.seeruk.bundle.resourcezones.ZoneChunks;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * The reset history, saved with the world. Its generated chunks are changed in place, as new ones
 * are found often.
 */
final class ZoneResetData extends SavedData {
    static final SavedDataType<ZoneResetData> TYPE = new SavedDataType<>(
        SeersResourceZones.id("zone_resets"),
        () -> new ZoneResetData(ResetHistory.EMPTY),
        ResetHistory.CODEC.xmap(ZoneResetData::new, ZoneResetData::snapshot),
        null
    );

    // Concurrent, as chunks can load on any level's thread
    private final Map<ResourceKey<Level>, Set<ChunkPos>> generated = new ConcurrentHashMap<>();
    private volatile int resets;
    private volatile Map<ResourceKey<Level>, Map<ChunkPos, Integer>> resetAt;

    private ZoneResetData(ResetHistory history) {
        replace(history);
    }

    static ZoneResetData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /**
     * Remembers the chunk as generated, and marks the data to be saved if the chunk's new.
     */
    void rememberGenerated(ResourceKey<Level> dimension, ChunkPos chunk) {
        if (generated.computeIfAbsent(dimension, ignored -> ConcurrentHashMap.newKeySet()).add(chunk)) {
            setDirty();
        }
    }

    ResetHistory snapshot() {
        return new ResetHistory(resets, new ZoneChunks(generated), resetAt);
    }

    /**
     * Replaces the history with what {@code update} returns for a snapshot of the history, and
     * marks the data to be saved if the history changed.
     */
    void update(UnaryOperator<ResetHistory> update) {
        final var current = snapshot();
        final var updated = update.apply(current);
        if (!current.equals(updated)) {
            replace(updated);
            setDirty();
        }
    }

    private void replace(ResetHistory history) {
        resets = history.resets();
        resetAt = history.resetAt();
        generated.clear();
        history.generated().chunks().forEach((dimension, chunks) -> {
            final var copied = ConcurrentHashMap.<ChunkPos>newKeySet();
            copied.addAll(chunks);
            generated.put(dimension, copied);
        });
    }
}
