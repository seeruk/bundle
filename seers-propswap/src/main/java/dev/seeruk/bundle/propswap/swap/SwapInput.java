package dev.seeruk.bundle.propswap.swap;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Describes how a tool was used on a block, as seen by a {@link Swap}.
 *
 * @param state     The state of the block that was clicked.
 * @param face      The face of the block that was clicked.
 * @param facing    The horizontal direction the player is facing.
 * @param crouching Whether the player was crouching when the block was clicked.
 * @param hitOffset Where inside the block the click landed, in block-local {@code [0, 1]} coordinates.
 */
public record SwapInput(BlockState state, Direction face, Direction facing, boolean crouching, Vec3 hitOffset) {
    private static final Vec3 CENTER = new Vec3(0.5, 0.5, 0.5);

    public SwapInput(BlockState state, Direction face, Direction facing, boolean crouching) {
        this(state, face, facing, crouching, CENTER);
    }
}
