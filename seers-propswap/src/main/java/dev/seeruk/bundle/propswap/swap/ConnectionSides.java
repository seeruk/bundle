package dev.seeruk.bundle.propswap.swap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/**
 * Picks the horizontal side of a connecting block (fence, pane, bar, or wall) targeted by a click.
 * Clicking a sticking-out arm targets that arm from any face, including its top or bottom. Clicking
 * the center post falls back to the clicked side face, or the direction the player is facing when
 * clicking the top or bottom.
 */
final class ConnectionSides {
    // Small tolerance for floating-point raycast rounding at a post corner or seam.
    private static final double EPSILON = 1e-4;

    private ConnectionSides() {}

    static Direction target(SwapInput input, Supplier<BlockState> post) {
        final var dx = input.hitOffset().x - 0.5;
        final var dz = input.hitOffset().z - 0.5;
        final var absX = Math.abs(dx);
        final var absZ = Math.abs(dz);

        if (input.face().getAxis().isVertical()) {
            if (onPost(post.get(), absX, absZ)) {
                return input.facing();
            }
            return absZ >= absX
                ? (dz < 0 ? Direction.NORTH : Direction.SOUTH)
                : (dx > 0 ? Direction.EAST : Direction.WEST);
        }

        if (absZ > absX + EPSILON) {
            return dz < 0 ? Direction.NORTH : Direction.SOUTH;
        }
        if (absX > absZ + EPSILON) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }

        return input.face();
    }

    private static boolean onPost(BlockState post, double absX, double absZ) {
        final var shape = post.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) {
            return true;
        }
        final var bounds = shape.bounds();
        final var halfX = Math.max(bounds.maxX - 0.5, 0.5 - bounds.minX);
        final var halfZ = Math.max(bounds.maxZ - 0.5, 0.5 - bounds.minZ);
        return absX <= halfX + EPSILON && absZ <= halfZ + EPSILON;
    }
}
