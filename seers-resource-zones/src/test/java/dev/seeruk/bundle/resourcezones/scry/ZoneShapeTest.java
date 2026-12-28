package dev.seeruk.bundle.resourcezones.scry;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ZoneShapeTest {
    @Nested
    class Of {
        @Test
        void shouldMakeNoZonesFromNoChunks() {
            assertEquals(List.of(), ZoneShape.of(Set.of()));
        }

        @Test
        void shouldMakeOneZoneFromChunksThatTouchAlongTheirSides() {
            final var chunks = Set.of(new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(1, 1));

            final var zones = ZoneShape.of(chunks);

            assertEquals(1, zones.size());
            assertEquals(3, zones.getFirst().chunks());
        }

        @Test
        void shouldMakeAZoneOfEachGroupOfChunksFromTheNorth() {
            final var south = Set.of(new ChunkPos(-5, 3), new ChunkPos(-4, 3));
            final var north = Set.of(new ChunkPos(10, -2));
            final var chunks = new HashSet<>(south);
            chunks.addAll(north);

            final var zones = ZoneShape.of(chunks);

            assertEquals(List.of(1, 2), zones.stream().map(ZoneShape::chunks).toList());
        }

        @Test
        void shouldMakeSeparateZonesOfChunksThatOnlyTouchAtTheirCorners() {
            final var zones = ZoneShape.of(Set.of(new ChunkPos(0, 0), new ChunkPos(1, 1)));

            assertEquals(2, zones.size());
        }
    }

    @Nested
    class Rectangles {
        @Test
        void shouldJoinABlockOfChunksIntoOneRectangle() {
            final var chunks = new HashSet<ChunkPos>();
            for (var x = -1; x <= 1; x++) {
                for (var z = 4; z <= 5; z++) {
                    chunks.add(new ChunkPos(x, z));
                }
            }

            assertEquals(List.of(new ChunkRectangle(-1, 4, 1, 5)), ZoneShape.rectangles(chunks));
        }

        @Test
        void shouldSplitAnLShapeWhereItsRowsChange() {
            final var chunks = Set.of(
                new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(2, 0),
                new ChunkPos(0, 1),
                new ChunkPos(0, 2)
            );

            assertEquals(
                List.of(new ChunkRectangle(0, 0, 2, 0), new ChunkRectangle(0, 1, 0, 2)),
                ZoneShape.rectangles(chunks)
            );
        }

        @Test
        void shouldCoverEachChunkOfARingOnce() {
            final var chunks = new HashSet<ChunkPos>();
            for (var x = 0; x <= 4; x++) {
                for (var z = 0; z <= 4; z++) {
                    if (x == 0 || x == 4 || z == 0 || z == 4) {
                        chunks.add(new ChunkPos(x, z));
                    }
                }
            }

            final var covered = new HashSet<ChunkPos>();
            var count = 0;
            for (final var rectangle : ZoneShape.rectangles(chunks)) {
                for (var x = rectangle.west(); x <= rectangle.east(); x++) {
                    for (var z = rectangle.north(); z <= rectangle.south(); z++) {
                        covered.add(new ChunkPos(x, z));
                        count++;
                    }
                }
            }

            assertEquals(chunks, covered);
            assertEquals(chunks.size(), count);
        }

        @Test
        void shouldKeepRowsWithAGapBetweenThemApart() {
            final var chunks = Set.of(new ChunkPos(0, 0), new ChunkPos(0, 2));

            assertEquals(
                List.of(new ChunkRectangle(0, 0, 0, 0), new ChunkRectangle(0, 2, 0, 2)),
                ZoneShape.rectangles(chunks)
            );
        }
    }

    @Nested
    class Connected {
        @Test
        void shouldReturnEmptyWhenStartIsntInChunks() {
            final var chunks = Set.of(new ChunkPos(0, 0), new ChunkPos(1, 0));

            assertEquals(Set.of(), ZoneShape.connected(chunks, new ChunkPos(5, 5)));
        }

        @Test
        void shouldReturnOnlyTheComponentTouchingAlongSides() {
            final var lShape = Set.of(new ChunkPos(0, 0), new ChunkPos(1, 0), new ChunkPos(1, 1));
            final var diagonal = new ChunkPos(2, 2);
            final var far = new ChunkPos(10, 10);
            final var all = new HashSet<>(lShape);
            all.add(diagonal);
            all.add(far);

            assertEquals(lShape, ZoneShape.connected(all, new ChunkPos(0, 0)));
            assertEquals(Set.of(diagonal), ZoneShape.connected(all, diagonal));
        }
    }
}
