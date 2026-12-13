package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.metrics.mixin.ChunkMapAccessor;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;

/**
 * How many chunks in a dimension are in each state. Chunks that are only partly generated, around
 * the edges of the ones that are needed, aren't counted in any state.
 *
 * @param loaded  Chunks that are ready to use.
 * @param ticking Loaded chunks that are close enough to a player, or otherwise kept active, for
 *                their entities to tick.
 * @param waiting Chunks that are needed, but haven't finished being loaded or generated yet.
 */
record ChunkCounts(int loaded, int ticking, int waiting) {
    static ChunkCounts of(ServerLevel level) {
        final var chunkMap = level.getChunkSource().chunkMap;
        var loaded = 0;
        var ticking = 0;
        var waiting = 0;

        for (final var chunk : ((ChunkMapAccessor) chunkMap).getVisibleChunkMap().values()) {
            if (!chunk.getFullStatus().isOrAfter(FullChunkStatus.FULL)) {
                continue;
            }
            if (!isLoaded(chunk)) {
                waiting++;
                continue;
            }

            loaded++;
            if (chunkMap.getDistanceManager().inEntityTickingRange(chunk.getPos().pack())) {
                ticking++;
            }
        }

        return new ChunkCounts(loaded, ticking, waiting);
    }

    private static boolean isLoaded(ChunkHolder chunk) {
        return chunk.getFullChunkFuture().getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).isSuccess();
    }
}
