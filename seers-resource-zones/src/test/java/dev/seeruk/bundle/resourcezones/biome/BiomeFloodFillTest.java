package dev.seeruk.bundle.resourcezones.biome;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BiomeFloodFillTest {
    @Test
    void floodFillsConnectedMatchingChunksAndIgnoresDiagonalsAndPockets() {
        final var biome = Set.of(
            new ChunkPos(0, 0),
            new ChunkPos(1, 0),
            new ChunkPos(1, 1),
            new ChunkPos(2, 2), // diagonal corner only
            new ChunkPos(5, 5)  // disconnected pocket
        );

        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 10, 1, 100, 1000, Set.of(), true, biome::contains
        );

        assertEquals(Set.of(new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(1, 1)), result.chunks());
        assertFalse(result.hitChunkLimit());
        assertFalse(result.hitVisitLimit());
    }

    @Test
    void snapsToTilesIncludingNegativeCoordinates() {
        // Chunk (-1, -1) belongs to tile (-1, -1) covering [-2..-1, -2..-1]
        final var biome = Set.of(new ChunkPos(-1, -1));

        final var result = BiomeFloodFill.fill(
            new ChunkPos(-1, -1), 0, 2, 100, 1000, Set.of(), true, biome::contains
        );

        assertEquals(
            Set.of(new ChunkPos(-2, -2), new ChunkPos(-2, -1), new ChunkPos(-1, -2), new ChunkPos(-1, -1)),
            result.chunks()
        );
    }

    @Test
    void floorsRadiusSmallerThanTileSizeToStartTile() {
        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 1, 2, 100, 1000, Set.of(), true, chunk -> true
        );

        assertEquals(Set.copyOf(BiomeFloodFill.chunksInTile(new ChunkPos(0, 0), 2)), result.chunks());
    }

    @Test
    void clampsExpansionToRadius() {
        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 2, 1, 100, 1000, Set.of(), true, chunk -> true
        );

        // 5x5 square from -2 to 2
        assertEquals(25, result.chunks().size());
        assertTrue(result.chunks().contains(new ChunkPos(-2, -2)));
        assertTrue(result.chunks().contains(new ChunkPos(2, 2)));
        assertFalse(result.chunks().contains(new ChunkPos(3, 0)));
    }

    @Test
    void stopsWithoutExceedingMaxChunks() {
        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 10, 2, 10, 1000, Set.of(), true, chunk -> true
        );

        // Each 2x2 tile adds 4 chunks, so stopping before exceeding 10 gives 2 tiles = 8 chunks
        assertEquals(8, result.chunks().size());
        assertTrue(result.hitChunkLimit());
        assertFalse(result.hitVisitLimit());
    }

    @Test
    void expandsThroughClaimedMatchingTilesWithoutCountingThemAgainstMaxChunks() {
        final var claimed = new HashSet<>(BiomeFloodFill.chunksInTile(new ChunkPos(0, 0), 2));
        final var eastTile = BiomeFloodFill.chunksInTile(new ChunkPos(2, 0), 2);
        final var biome = new HashSet<>(claimed);
        biome.addAll(eastTile);

        // Starting inside the already-claimed tile still walks through it to grab the 4 new chunks
        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 4, 2, 4, 1000, claimed, true, biome::contains
        );

        assertEquals(Set.copyOf(eastTile), result.chunks());
        assertFalse(result.hitChunkLimit());
    }

    @Test
    void doesNotTraverseThroughClaimedNonMatchingTileWhenAdding() {
        final var claimedBarrier = Set.of(new ChunkPos(1, 0));
        final var biome = Set.of(new ChunkPos(0, 0), new ChunkPos(2, 0));

        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 4, 1, 100, 1000, claimedBarrier, true, biome::contains
        );

        assertEquals(Set.of(new ChunkPos(0, 0)), result.chunks());
    }

    @Test
    void stopsWhenVisitLimitIsReached() {
        final var claimed = new HashSet<ChunkPos>();
        for (var x = -10; x <= 10; x++) {
            for (var z = -10; z <= 10; z++) {
                claimed.add(new ChunkPos(x, z));
            }
        }

        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 10, 1, 100, 5, claimed, true, chunk -> true
        );

        assertEquals(Set.of(), result.chunks());
        assertFalse(result.hitChunkLimit());
        assertTrue(result.hitVisitLimit());
    }

    @Test
    void removeOnlyChecksAndCollectsClaimedChunksInMatchingTiles() {
        // Tile (0, 0) has claimed (0, 0) and (1, 0), where (0, 0) matches.
        // Tile (1, 0) has claimed (2, 0) which doesn't match, plus unclaimed (3, 1) which does.
        final var claimed = Set.of(new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(2, 0));
        final var biome = Set.of(new ChunkPos(0, 0), new ChunkPos(3, 1));
        final var checked = new HashSet<ChunkPos>();

        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 10, 2, 100, 1000, claimed, false,
            chunk -> {
                checked.add(chunk);
                return biome.contains(chunk);
            }
        );

        assertEquals(Set.of(new ChunkPos(0, 0), new ChunkPos(1, 0)), result.chunks());
        assertTrue(claimed.containsAll(checked), "Remove sampled unclaimed chunks: " + checked);
    }

    @Test
    void removeFloodFillsAcrossMultipleClaimedMatchingTiles() {
        final var claimed = new HashSet<ChunkPos>();
        claimed.addAll(BiomeFloodFill.chunksInTile(new ChunkPos(0, 0), 2));
        claimed.addAll(BiomeFloodFill.chunksInTile(new ChunkPos(2, 0), 2));
        claimed.add(new ChunkPos(4, 0)); // matching chunk in tile (2, 0) that doesn't match
        final var biome = Set.of(new ChunkPos(0, 0), new ChunkPos(3, 1));

        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 10, 2, 100, 1000, claimed, false, biome::contains
        );

        final var expected = new HashSet<ChunkPos>();
        expected.addAll(BiomeFloodFill.chunksInTile(new ChunkPos(0, 0), 2));
        expected.addAll(BiomeFloodFill.chunksInTile(new ChunkPos(2, 0), 2));
        assertEquals(expected, result.chunks());
    }

    @Test
    void removeStartingOnUnclaimedTileDoesNotSampleBiome() {
        final var sampled = new AtomicBoolean();

        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 10, 2, 100, 1000, Set.of(new ChunkPos(2, 0)), false,
            chunk -> {
                sampled.set(true);
                return true;
            }
        );

        assertEquals(Set.of(), result.chunks());
        assertFalse(sampled.get());
    }

    @Test
    void returnsEmptyWhenStartTileDoesntMatchBiome() {
        final var result = BiomeFloodFill.fill(
            new ChunkPos(0, 0), 10, 2, 100, 1000, Set.of(), true, chunk -> false
        );

        assertEquals(Set.of(), result.chunks());
        assertFalse(result.hitChunkLimit());
        assertFalse(result.hitVisitLimit());
    }
}
