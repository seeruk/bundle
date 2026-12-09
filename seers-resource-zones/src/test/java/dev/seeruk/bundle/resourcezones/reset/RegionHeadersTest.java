package dev.seeruk.bundle.resourcezones.reset;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RegionHeadersTest {
    // Long enough for a chunk in the first sector after the header
    private static final long FILE_SIZE = 3 * 4096;

    @Nested
    class Stored {
        @Test
        void findsChunksWithAnEntry() {
            final var stored = new ChunkPos(1, 0);
            final var header = header(1);

            assertEquals(Set.of(stored), RegionHeaders.stored(header, FILE_SIZE, Set.of(stored, new ChunkPos(2, 0))));
        }

        @Test
        void findsNegativeChunksByTheirPlaceInTheRegion() {
            // The last chunk of region -1, -1
            final var chunk = new ChunkPos(-1, -1);

            assertEquals(Set.of(chunk), RegionHeaders.stored(header(1023), FILE_SIZE, Set.of(chunk)));
        }

        @Test
        void readsAHeaderCutShortAsEmptyWhereItsMissing() {
            final var kept = new ChunkPos(1, 0);
            final var cutOff = new ChunkPos(30, 0);
            final var header = header(1, 30).limit(100);

            assertEquals(Set.of(kept), RegionHeaders.stored(header, FILE_SIZE, Set.of(kept, cutOff)));
        }

        @Test
        void leavesOutChunksTheGameWouldntLoad() {
            final var header = header(1);
            final var chunk = new ChunkPos(1, 0);
            header.putInt(Integer.BYTES, 0x101);

            assertEquals(Set.of(), RegionHeaders.stored(header, FILE_SIZE, Set.of(chunk)), "In the header's sectors");

            header.putInt(Integer.BYTES, 0x200);
            assertEquals(Set.of(), RegionHeaders.stored(header, FILE_SIZE, Set.of(chunk)), "With no sectors");

            header.putInt(Integer.BYTES, 0x201);
            assertEquals(Set.of(), RegionHeaders.stored(header, RegionHeaders.SIZE, Set.of(chunk)), "Past the file's end");
        }
    }

    @Test
    void namesTheRegionFile() {
        assertEquals("r.-1.1.mca", RegionHeaders.fileName(new ChunkPos(-1, 32)));
    }

    /**
     * A header with only the given entries set.
     */
    static ByteBuffer header(int... entries) {
        final var header = ByteBuffer.allocate(RegionHeaders.SIZE);
        for (final var entry : entries) {
            header.putInt(entry * Integer.BYTES, 0x201);
        }

        return header;
    }
}
