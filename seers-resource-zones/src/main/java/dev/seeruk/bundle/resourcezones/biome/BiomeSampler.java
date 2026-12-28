package dev.seeruk.bundle.resourcezones.biome;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.NoiseBiomeResolver;

import java.util.function.Predicate;

/**
 * Tests whether a chunk contains a target biome at any height, by sampling the dimension's noise
 * biome source directly without loading or generating chunks.
 */
public final class BiomeSampler {
    // Vertical stride in biome quarts (1 quart = 4 blocks, so 4 quarts = 16 blocks).
    private static final int Y_STEP_QUARTS = 4;
    // Horizontal quart offsets inside each 4x4 chunk footprint.
    private static final int[] XZ_OFFSETS = {0, 2};

    private BiomeSampler() {}

    /**
     * Returns a predicate that checks whether a chunk contains {@code biome} at any sampled Y
     * position across the dimension's build height.
     *
     * <p>Sampling uses a coarse 2×2 horizontal grid and a 16-block vertical stride, returning as
     * soon as any sample matches, so large scans stay responsive while still detecting underground
     * biomes such as lush caves or deep dark.
     */
    public static Predicate<ChunkPos> matcher(ServerLevel level, Holder.Reference<Biome> biome) {
        final var target = biome.key();
        final var chunkSource = level.getChunkSource();
        final var resolver = chunkSource.getGenerator().getBiomeSource().createCachingResolver(chunkSource.randomState());
        final var minQ = QuartPos.fromBlock(level.getMinY());
        final var maxQ = QuartPos.fromBlock(level.getMaxY());

        return chunk -> {
            final var baseX = QuartPos.fromBlock(chunk.getMinBlockX());
            final var baseZ = QuartPos.fromBlock(chunk.getMinBlockZ());

            for (var y = minQ; y <= maxQ; y += Y_STEP_QUARTS) {
                if (matchesSlice(resolver, target, baseX, baseZ, y)) {
                    return true;
                }
            }

            if ((maxQ - minQ) % Y_STEP_QUARTS != 0) {
                return matchesSlice(resolver, target, baseX, baseZ, maxQ);
            }
            return false;
        };
    }

    private static boolean matchesSlice(
        NoiseBiomeResolver resolver,
        ResourceKey<Biome> target,
        int baseX,
        int baseZ,
        int y
    ) {
        for (final var dx : XZ_OFFSETS) {
            for (final var dz : XZ_OFFSETS) {
                if (resolver.getNoiseBiome(baseX + dx, y, baseZ + dz).is(target)) {
                    return true;
                }
            }
        }
        return false;
    }
}
