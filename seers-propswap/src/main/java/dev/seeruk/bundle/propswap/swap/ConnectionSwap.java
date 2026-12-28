package dev.seeruk.bundle.propswap.swap;

import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * Toggles the connections of fences, glass panes and bars.
 */
public final class ConnectionSwap implements Swap {
    @Override
    public boolean supports(BlockState state) {
        return state.getBlock() instanceof CrossCollisionBlock;
    }

    @Override
    public Optional<SwapResult> swap(SwapInput input) {
        if (input.crouching()) {
            return Optional.of(toggleAll(input.state()).locked());
        }

        // Clicking an arm targets that arm from any face; clicking the top/bottom of the post uses facing
        final var side = ConnectionSides.target(input, () -> postState(input.state()));
        return Optional.of(SwapResult.cycled(
            input.state(),
            CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(side),
            false
        ).locked());
    }

    private static BlockState postState(BlockState state) {
        var post = state.getBlock().defaultBlockState();
        for (final var property : CrossCollisionBlock.PROPERTY_BY_DIRECTION.values()) {
            post = post.setValue(property, false);
        }
        return post;
    }

    private static SwapResult toggleAll(BlockState state) {
        final var sides = CrossCollisionBlock.PROPERTY_BY_DIRECTION.values();
        final var connect = sides.stream().noneMatch(state::getValue);

        var updated = state;
        for (final var side : sides) {
            updated = updated.setValue(side, connect);
        }

        return SwapResult.changed(updated, "sides", String.valueOf(connect));
    }
}
