package dev.seeruk.bundle.resourcezones.boundary;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One straight outside wall of a resource zone, merged from contiguous chunk sides facing the same
 * direction. Coordinates are block coordinates along the chunk boundary line.
 *
 * <p>For {@code NORTH}/{@code SOUTH} walls, {@code z1 == z2} and {@code x1 < x2}. For
 * {@code WEST}/{@code EAST} walls, {@code x1 == x2} and {@code z1 < z2}.
 *
 * @param x1     Start block X.
 * @param z1     Start block Z.
 * @param x2     End block X.
 * @param z2     End block Z.
 * @param facing Which horizontal direction the wall faces (outward from the zone).
 */
public record BoundarySegment(int x1, int z1, int x2, int z2, Direction facing) {
    private static final List<Direction> SIDES = Direction.Plane.HORIZONTAL.stream().toList();

    private static final StreamCodec<ByteBuf, Direction> DIRECTION_CODEC = ByteBufCodecs.VAR_INT.map(
        Direction::from2DDataValue,
        Direction::get2DDataValue
    );

    public static final StreamCodec<ByteBuf, BoundarySegment> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, BoundarySegment::x1,
        ByteBufCodecs.VAR_INT, BoundarySegment::z1,
        ByteBufCodecs.VAR_INT, BoundarySegment::x2,
        ByteBufCodecs.VAR_INT, BoundarySegment::z2,
        DIRECTION_CODEC, BoundarySegment::facing,
        BoundarySegment::new
    );

    public BoundarySegment {
        if (!facing.getAxis().isHorizontal()) {
            throw new IllegalArgumentException("Not a horizontal side: " + facing);
        }
    }

    /**
     * Length of the wall in blocks.
     */
    public int length() {
        return Math.abs(x2 - x1) + Math.abs(z2 - z1);
    }

    /**
     * Computes the outer boundary of the given chunks and merges contiguous collinear sides facing
     * the same direction into straight wall segments, sorted deterministically.
     */
    public static List<BoundarySegment> fromChunks(Set<ChunkPos> chunks) {
        if (chunks.isEmpty()) {
            return List.of();
        }

        // facing -> line coord (z for N/S, x for W/E) -> start block coords along that line
        final var lines = new EnumMap<Direction, Map<Integer, List<Integer>>>(Direction.class);
        for (final var chunk : chunks) {
            final var minX = chunk.getMinBlockX();
            final var minZ = chunk.getMinBlockZ();
            for (final var side : SIDES) {
                if (chunks.contains(new ChunkPos(chunk.x() + side.getStepX(), chunk.z() + side.getStepZ()))) {
                    continue;
                }

                final int lineCoord;
                final int start;
                switch (side) {
                    case NORTH -> {
                        lineCoord = minZ;
                        start = minX;
                    }
                    case SOUTH -> {
                        lineCoord = minZ + SectionPos.SECTION_SIZE;
                        start = minX;
                    }
                    case WEST -> {
                        lineCoord = minX;
                        start = minZ;
                    }
                    case EAST -> {
                        lineCoord = minX + SectionPos.SECTION_SIZE;
                        start = minZ;
                    }
                    default -> throw new IllegalStateException("Unexpected side: " + side);
                }

                lines.computeIfAbsent(side, ignored -> new HashMap<>())
                    .computeIfAbsent(lineCoord, ignored -> new ArrayList<>())
                    .add(start);
            }
        }

        final var segments = new ArrayList<BoundarySegment>();
        for (final var side : SIDES) {
            final var byLine = lines.get(side);
            if (byLine == null) {
                continue;
            }

            final var sortedLines = byLine.keySet().stream().sorted().toList();
            for (final var lineCoord : sortedLines) {
                final var starts = byLine.get(lineCoord);
                starts.sort(Comparator.naturalOrder());

                var runStart = starts.getFirst();
                var runEnd = runStart + SectionPos.SECTION_SIZE;
                for (var i = 1; i < starts.size(); i++) {
                    final var next = starts.get(i);
                    if (next == runEnd) {
                        runEnd = next + SectionPos.SECTION_SIZE;
                    } else {
                        segments.add(segment(side, lineCoord, runStart, runEnd));
                        runStart = next;
                        runEnd = next + SectionPos.SECTION_SIZE;
                    }
                }
                segments.add(segment(side, lineCoord, runStart, runEnd));
            }
        }

        return List.copyOf(segments);
    }

    private static BoundarySegment segment(Direction facing, int lineCoord, int start, int end) {
        return switch (facing) {
            case NORTH, SOUTH -> new BoundarySegment(start, lineCoord, end, lineCoord, facing);
            case WEST, EAST -> new BoundarySegment(lineCoord, start, lineCoord, end, facing);
            default -> throw new IllegalArgumentException("Not a horizontal side: " + facing);
        };
    }
}
