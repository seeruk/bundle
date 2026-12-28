package dev.seeruk.bundle.resourcezones.biome;

import net.minecraft.world.level.ChunkPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Flood-fills contiguous tiles of chunks matching a biome, clamped to a radius around the start
 * chunk and capped at a maximum number of changed chunks.
 *
 * <p>Working in {@code tileSize × tileSize} chunk tiles reduces jagged perimeter edges caused by
 * narrow biome fingers or 1-chunk noise. Coordinates use floor division so negative chunk
 * coordinates align on the same tile grid as positive ones.
 */
public final class BiomeFloodFill {
    private BiomeFloodFill() {}

    /**
     * The outcome of a flood-fill.
     *
     * @param chunks        The chunks selected to add or remove (unclaimed for add, claimed for
     *                      remove).
     * @param hitChunkLimit Whether traversal stopped because adding the next tile would have
     *                      exceeded {@code maxChunks}.
     * @param hitVisitLimit Whether traversal stopped because {@code maxVisitedTiles} tiles were
     *                      inspected.
     */
    public record Result(Set<ChunkPos> chunks, boolean hitChunkLimit, boolean hitVisitLimit) {}

    private record Tile(int x, int z) {}

    /**
     * Runs a 4-neighbor BFS across chunk tiles starting at {@code start}.
     *
     * <p>When {@code adding}, already-claimed matching tiles are traversed without counting their
     * chunks against {@code maxChunks}, so an admin can expand an existing biome zone from either
     * inside it or an unclaimed area. When removing, only tiles containing at least one claimed
     * chunk are checked and traversed.
     *
     * @param start           The chunk to start from.
     * @param radiusChunks    How far from the start tile (in chunks, Chebyshev) to expand.
     * @param tileSize        The width and height of each snapped tile, in chunks (at least 1).
     * @param maxChunks       Maximum number of chunks to collect in {@link Result#chunks()}.
     * @param maxVisitedTiles Safety limit on how many tiles may be inspected.
     * @param claimed         Chunks currently treated as part of a resource zone (saved + staged).
     * @param adding          {@code true} to collect unclaimed matching chunks; {@code false} to
     *                        collect claimed matching chunks.
     * @param matchesBiome    Whether a single chunk matches the target biome.
     */
    public static Result fill(
        ChunkPos start,
        int radiusChunks,
        int tileSize,
        int maxChunks,
        int maxVisitedTiles,
        Set<ChunkPos> claimed,
        boolean adding,
        Predicate<ChunkPos> matchesBiome
    ) {
        if (tileSize < 1) {
            throw new IllegalArgumentException("tileSize must be at least 1: " + tileSize);
        }
        if (radiusChunks < 0) {
            throw new IllegalArgumentException("radiusChunks must be non-negative: " + radiusChunks);
        }
        if (maxChunks <= 0 || maxVisitedTiles <= 0) {
            return new Result(Set.of(), false, false);
        }

        final var startTile = tileOf(start, tileSize);
        final var maxTileDistance = Math.floorDiv(radiusChunks, tileSize);

        final var queue = new ArrayDeque<Tile>();
        final var seen = new HashSet<Tile>();
        final var selected = new HashSet<ChunkPos>();
        var visited = 0;
        var hitChunkLimit = false;
        var hitVisitLimit = false;

        seen.add(startTile);
        queue.add(startTile);

        while (!queue.isEmpty()) {
            if (visited >= maxVisitedTiles) {
                hitVisitLimit = true;
                break;
            }
            final var tile = queue.remove();
            visited++;

            final var tileChunks = chunksIn(tile, tileSize);
            final var toChange = new ArrayList<ChunkPos>(tileChunks.size());
            for (final var chunk : tileChunks) {
                if (claimed.contains(chunk) != adding) {
                    toChange.add(chunk);
                }
            }

            if (!adding && toChange.isEmpty()) {
                continue;
            }

            final var toTest = adding ? tileChunks : toChange;
            if (!matchesAny(toTest, matchesBiome)) {
                continue;
            }

            if (!toChange.isEmpty()) {
                if (selected.size() + toChange.size() > maxChunks) {
                    hitChunkLimit = true;
                    break;
                }
                selected.addAll(toChange);
            }

            enqueueNeighbor(queue, seen, new Tile(tile.x() + 1, tile.z()), startTile, maxTileDistance);
            enqueueNeighbor(queue, seen, new Tile(tile.x() - 1, tile.z()), startTile, maxTileDistance);
            enqueueNeighbor(queue, seen, new Tile(tile.x(), tile.z() + 1), startTile, maxTileDistance);
            enqueueNeighbor(queue, seen, new Tile(tile.x(), tile.z() - 1), startTile, maxTileDistance);
        }

        return new Result(Set.copyOf(selected), hitChunkLimit, hitVisitLimit);
    }

    /**
     * All chunks inside the snapped tile containing {@code chunk}.
     */
    public static List<ChunkPos> chunksInTile(ChunkPos chunk, int tileSize) {
        if (tileSize < 1) {
            throw new IllegalArgumentException("tileSize must be at least 1: " + tileSize);
        }
        return chunksIn(tileOf(chunk, tileSize), tileSize);
    }

    private static Tile tileOf(ChunkPos chunk, int tileSize) {
        return new Tile(Math.floorDiv(chunk.x(), tileSize), Math.floorDiv(chunk.z(), tileSize));
    }

    private static List<ChunkPos> chunksIn(Tile tile, int tileSize) {
        final var minX = tile.x() * tileSize;
        final var minZ = tile.z() * tileSize;
        final var chunks = new ArrayList<ChunkPos>(tileSize * tileSize);
        for (var x = 0; x < tileSize; x++) {
            for (var z = 0; z < tileSize; z++) {
                chunks.add(new ChunkPos(minX + x, minZ + z));
            }
        }
        return chunks;
    }

    private static boolean matchesAny(List<ChunkPos> chunks, Predicate<ChunkPos> matchesBiome) {
        for (final var chunk : chunks) {
            if (matchesBiome.test(chunk)) {
                return true;
            }
        }
        return false;
    }

    private static void enqueueNeighbor(
        ArrayDeque<Tile> queue,
        Set<Tile> seen,
        Tile neighbor,
        Tile startTile,
        int maxTileDistance
    ) {
        final var dx = Math.abs(neighbor.x() - startTile.x());
        final var dz = Math.abs(neighbor.z() - startTile.z());
        if (dx <= maxTileDistance && dz <= maxTileDistance && seen.add(neighbor)) {
            queue.add(neighbor);
        }
    }
}
