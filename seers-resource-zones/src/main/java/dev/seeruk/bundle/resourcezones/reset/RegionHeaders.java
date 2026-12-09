package dev.seeruk.bundle.resourcezones.reset;

import net.minecraft.world.level.ChunkPos;

import java.nio.ByteBuffer;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads which chunks a region file stores, from its header, the way the game does. The header
 * starts the file, with an int for each of the region's 32 by 32 chunks, giving the sector the
 * chunk starts at and how many sectors it takes up. It's 0 if the chunk isn't stored (e.g. because
 * MCA Selector deleted it).
 */
public final class RegionHeaders {
    // One int for each of a region's chunks
    public static final int SIZE = 32 * 32 * Integer.BYTES;

    // The header and the chunks' timestamps take up the first two sectors
    private static final int FIRST_CHUNK_SECTOR = 2;
    private static final int SECTOR_BYTES = 4096;

    private RegionHeaders() {}

    /**
     * Which of the chunks the header says are stored. Like the game, a header that's cut short
     * reads as 0 where it's missing, and a chunk whose entry points outside the chunks' sectors or
     * past the end of the file isn't stored.
     *
     * @param header   The start of a region file, from its first byte to its limit.
     * @param fileSize The size of the whole region file, in bytes.
     * @param chunks   Chunks in the header's region.
     */
    public static Set<ChunkPos> stored(ByteBuffer header, long fileSize, Set<ChunkPos> chunks) {
        return chunks.stream()
            .filter(chunk -> isStored(entry(header, chunk), fileSize))
            .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The name of the region file the chunk's stored in, e.g. {@code r.0.-1.mca}.
     */
    public static String fileName(ChunkPos chunk) {
        return "r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca";
    }

    private static int entry(ByteBuffer header, ChunkPos chunk) {
        final var position = (chunk.getRegionLocalX() + chunk.getRegionLocalZ() * 32) * Integer.BYTES;
        if (position + Integer.BYTES > header.limit()) {
            return 0;
        }

        return header.getInt(position);
    }

    private static boolean isStored(int entry, long fileSize) {
        final var sector = entry >>> 8;
        final var sectors = entry & 0xFF;
        return sector >= FIRST_CHUNK_SECTOR && sectors > 0 && (long) sector * SECTOR_BYTES <= fileSize;
    }
}
