package dev.seeruk.bundle.propswap.swap;

import net.minecraft.core.Direction;

/**
 * Picks the horizontal side of a connecting block (fence, pane, bar, or wall) targeted by a click.
 * Clicking a sticking-out arm targets that arm from any side, while clicking the center post (or
 * right along a corner seam) falls back to the clicked face. Clicking the top or bottom keeps using
 * the direction the player is facing.
 */
final class ConnectionSides {
    // Small tolerance for floating-point raycast rounding at a post corner or seam.
    private static final double EPSILON = 1e-4;

    private ConnectionSides() {}

    static Direction target(SwapInput input) {
        if (input.face().getAxis().isVertical()) {
            return input.facing();
        }

        final var dx = input.hitOffset().x - 0.5;
        final var dz = input.hitOffset().z - 0.5;
        final var absX = Math.abs(dx);
        final var absZ = Math.abs(dz);

        if (absZ > absX + EPSILON) {
            return dz < 0 ? Direction.NORTH : Direction.SOUTH;
        }
        if (absX > absZ + EPSILON) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }

        return input.face();
    }
}
