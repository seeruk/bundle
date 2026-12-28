package dev.seeruk.bundle.resourcezones.boundary;

import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class BoundarySegmentTest {
    @Test
    void emptyChunksGiveNoSegments() {
        assertEquals(List.of(), BoundarySegment.fromChunks(Set.of()));
    }

    @Test
    void singleChunkGivesFourWalls() {
        final var segments = BoundarySegment.fromChunks(Set.of(new ChunkPos(0, 0)));

        assertEquals(
            Set.of(
                new BoundarySegment(0, 0, 16, 0, Direction.NORTH),
                new BoundarySegment(0, 16, 16, 16, Direction.SOUTH),
                new BoundarySegment(0, 0, 0, 16, Direction.WEST),
                new BoundarySegment(16, 0, 16, 16, Direction.EAST)
            ),
            Set.copyOf(segments)
        );
    }

    @Test
    void mergesContiguousRectangleIntoFourWalls() {
        final var chunks = new HashSet<ChunkPos>();
        for (var x = -1; x <= 1; x++) {
            for (var z = 2; z <= 3; z++) {
                chunks.add(new ChunkPos(x, z));
            }
        }

        final var segments = BoundarySegment.fromChunks(chunks);

        assertEquals(
            Set.of(
                new BoundarySegment(-16, 32, 32, 32, Direction.NORTH),
                new BoundarySegment(-16, 64, 32, 64, Direction.SOUTH),
                new BoundarySegment(-16, 32, -16, 64, Direction.WEST),
                new BoundarySegment(32, 32, 32, 64, Direction.EAST)
            ),
            Set.copyOf(segments)
        );
    }

    @Test
    void keepsGapsSeparateAndOutlinesHoles() {
        // 3x3 ring with center hole removed
        final var chunks = new HashSet<ChunkPos>();
        for (var x = 0; x <= 2; x++) {
            for (var z = 0; z <= 2; z++) {
                if (x != 1 || z != 1) {
                    chunks.add(new ChunkPos(x, z));
                }
            }
        }

        final var segments = BoundarySegment.fromChunks(chunks);

        assertEquals(8, segments.size());
        assertEquals(
            Set.of(
                // Outer boundary
                new BoundarySegment(0, 0, 48, 0, Direction.NORTH),
                new BoundarySegment(0, 48, 48, 48, Direction.SOUTH),
                new BoundarySegment(0, 0, 0, 48, Direction.WEST),
                new BoundarySegment(48, 0, 48, 48, Direction.EAST),
                // Inner hole walls face into the hole
                new BoundarySegment(16, 16, 32, 16, Direction.SOUTH),
                new BoundarySegment(16, 32, 32, 32, Direction.NORTH),
                new BoundarySegment(16, 16, 16, 32, Direction.EAST),
                new BoundarySegment(32, 16, 32, 32, Direction.WEST)
            ),
            Set.copyOf(segments)
        );
    }

    @Test
    void separatesCollinearEdgesWithAGap() {
        final var segments = BoundarySegment.fromChunks(Set.of(new ChunkPos(0, 0), new ChunkPos(2, 0)));

        final var northWalls = segments.stream().filter(s -> s.facing() == Direction.NORTH).toList();
        assertEquals(
            List.of(
                new BoundarySegment(0, 0, 16, 0, Direction.NORTH),
                new BoundarySegment(32, 0, 48, 0, Direction.NORTH)
            ),
            northWalls
        );
    }
}
