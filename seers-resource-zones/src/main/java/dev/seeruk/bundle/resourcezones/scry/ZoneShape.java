package dev.seeruk.bundle.resourcezones.scry;

import net.minecraft.world.level.ChunkPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * One resource zone, i.e. zone chunks that touch each other along their sides, as rectangles.
 *
 * @param chunks     How many chunks it covers.
 * @param rectangles The chunks it covers, as rectangles that don't overlap.
 */
public record ZoneShape(int chunks, List<ChunkRectangle> rectangles) {
    // Chunks from the north to the south, then from the west to the east
    private static final Comparator<ChunkPos> NORTH_WEST_FIRST =
        Comparator.comparingInt(ChunkPos::z).thenComparingInt(ChunkPos::x);

    public ZoneShape {
        rectangles = List.copyOf(rectangles);
    }

    /**
     * The zones that zone chunks make, from the one with the northernmost chunk (then westernmost)
     * to the south, so they're in the same order each time.
     */
    public static List<ZoneShape> of(Set<ChunkPos> chunks) {
        final var left = new HashSet<>(chunks);
        final var zones = new ArrayList<ZoneShape>();
        for (final var chunk : chunks.stream().sorted(NORTH_WEST_FIRST).toList()) {
            if (left.contains(chunk)) {
                final var zone = connected(left, chunk);
                left.removeAll(zone);
                zones.add(new ZoneShape(zone.size(), rectangles(zone)));
            }
        }
        return zones;
    }

    /**
     * The chunks as rectangles, by joining each row's runs of chunks, then joining runs that have
     * the same ends in rows next to each other. They're sorted from the north, then the west.
     */
    static List<ChunkRectangle> rectangles(Collection<ChunkPos> chunks) {
        final var rectangles = new ArrayList<ChunkRectangle>();
        // The rectangles that reach the row before, by their ends
        var reaching = new HashMap<Ends, ChunkRectangle>();
        var lastRow = Integer.MIN_VALUE;
        for (final var row : rows(chunks).entrySet()) {
            final int z = row.getKey();
            if (z != lastRow + 1) {
                rectangles.addAll(reaching.values());
                reaching.clear();
            }
            final var continuing = new HashMap<Ends, ChunkRectangle>();
            for (final var ends : row.getValue()) {
                final var above = reaching.remove(ends);
                continuing.put(ends, above == null ? ends.rectangle(z) : above.withSouth(z));
            }
            rectangles.addAll(reaching.values());
            reaching = continuing;
            lastRow = z;
        }
        rectangles.addAll(reaching.values());
        rectangles.sort(Comparator.comparingInt(ChunkRectangle::north).thenComparingInt(ChunkRectangle::west));
        return rectangles;
    }

    /**
     * All chunks connected to {@code start} along their sides within {@code chunks}, or an empty
     * set if {@code start} isn't in {@code chunks}.
     */
    public static Set<ChunkPos> connected(Set<ChunkPos> chunks, ChunkPos start) {
        if (!chunks.contains(start)) {
            return Set.of();
        }

        final var visited = new HashSet<ChunkPos>();
        final var queue = new ArrayDeque<ChunkPos>();
        visited.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            final var at = queue.remove();
            for (final var side : sides(at)) {
                if (chunks.contains(side) && visited.add(side)) {
                    queue.add(side);
                }
            }
        }
        return Set.copyOf(visited);
    }

    // The chunks next to a chunk, along its sides
    private static List<ChunkPos> sides(ChunkPos chunk) {
        return List.of(
            new ChunkPos(chunk.x(), chunk.z() - 1),
            new ChunkPos(chunk.x() + 1, chunk.z()),
            new ChunkPos(chunk.x(), chunk.z() + 1),
            new ChunkPos(chunk.x() - 1, chunk.z())
        );
    }

    /**
     * The ends of each row's runs of chunks next to each other, by the rows' z, from the north to
     * the south, then from the west to the east.
     */
    private static SortedMap<Integer, List<Ends>> rows(Collection<ChunkPos> chunks) {
        final var rows = new TreeMap<Integer, List<Ends>>();
        for (final var chunk : chunks.stream().sorted(NORTH_WEST_FIRST).toList()) {
            final var runs = rows.computeIfAbsent(chunk.z(), _ -> new ArrayList<>());
            final var last = runs.isEmpty() ? null : runs.getLast();
            if (last != null && last.east() + 1 == chunk.x()) {
                runs.set(runs.size() - 1, new Ends(last.west(), chunk.x()));
            } else {
                runs.add(new Ends(chunk.x(), chunk.x()));
            }
        }
        return rows;
    }

    /**
     * Where a run of chunks next to each other in a row starts and ends.
     *
     * @param west The x of its westernmost chunk.
     * @param east The x of its easternmost chunk.
     */
    private record Ends(int west, int east) {
        // The rectangle of the run, in the row at `z`
        ChunkRectangle rectangle(int z) {
            return new ChunkRectangle(west, z, east, z);
        }
    }
}
