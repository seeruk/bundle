package dev.seeruk.bundle.resourcezones.scry;

/**
 * The chunks from one chunk to another, both included.
 *
 * @param west  The x of its westernmost chunks.
 * @param north The z of its northernmost chunks.
 * @param east  The x of its easternmost chunks.
 * @param south The z of its southernmost chunks.
 */
public record ChunkRectangle(int west, int north, int east, int south) {
    /**
     * This rectangle, reaching south to the row at {@code z}.
     */
    public ChunkRectangle withSouth(int z) {
        return new ChunkRectangle(west, north, east, z);
    }
}
