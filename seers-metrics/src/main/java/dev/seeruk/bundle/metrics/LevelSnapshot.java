package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.metrics.mixin.LevelAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;

import java.util.HashMap;
import java.util.Map;

/**
 * What was in a dimension at one moment. A snapshot must be taken on the server thread, but is safe
 * to use on any thread after that.
 *
 * @param dimension            The dimension's ID.
 * @param players              How many players were in it.
 * @param entities             How many of each type of entity were loaded, if there were any.
 * @param tickingBlockEntities How many loaded block entities were ticking (e.g. hoppers).
 * @param chunks               How many chunks were loaded, or waiting to be.
 */
record LevelSnapshot(
    String dimension,
    int players,
    Map<EntityType<?>, Integer> entities,
    int tickingBlockEntities,
    ChunkCounts chunks
) {
    static LevelSnapshot of(ServerLevel level) {
        final var entities = new HashMap<EntityType<?>, Integer>();
        for (final var entity : level.getAllEntities()) {
            entities.merge(entity.getType(), 1, Integer::sum);
        }

        return new LevelSnapshot(
            level.dimension().identifier().toString(),
            level.players().size(),
            Map.copyOf(entities),
            countTickingBlockEntities(level),
            ChunkCounts.of(level)
        );
    }

    // Vanilla keeps tickers for every loaded block entity that can tick, and skips any that are too
    // far from players
    private static int countTickingBlockEntities(ServerLevel level) {
        var ticking = 0;
        for (final var ticker : ((LevelAccessor) level).getBlockEntityTickers()) {
            if (!ticker.isRemoved() && level.shouldTickBlocksAt(ticker.getPos())) {
                ticking++;
            }
        }
        return ticking;
    }
}
