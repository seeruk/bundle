package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.propswap.api.PropSwapEvents;
import dev.seeruk.bundle.propswap.lock.LockedBlocks;
import dev.seeruk.bundle.propswap.swap.SwapInput;
import dev.seeruk.bundle.propswap.swap.SwapResult;
import dev.seeruk.bundle.propswap.swap.Swaps;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Handles players using a tool on a block while PropSwap is enabled.
 */
public final class PropSwapInteraction {
    // Same flags as the debug stick, so neighbours don't update their shape.
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private PropSwapInteraction() {}

    /**
     * Swaps the block the player used, if PropSwap is enabled for them and the block can be
     * swapped, changing its locks and taking what the swap costs from the player's inventory.
     * Returns {@code PASS} whenever PropSwap shouldn't do anything, leaving it to Vanilla.
     */
    public static InteractionResult swap(
        Player player,
        Level level,
        InteractionHand hand,
        BlockHitResult hit,
        PropSwapConfig.Messages messages
    ) {
        if (level.isClientSide() || player.isSpectator() || !PropSwapMode.isEnabled(player)) {
            return InteractionResult.PASS;
        }

        final var stack = player.getItemInHand(hand);
        final var pos = hit.getBlockPos();
        final var original = level.getBlockState(pos);

        if (!PropSwapTargets.allowed(player, stack, original, pos)) {
            return InteractionResult.PASS;
        }

        final var hitOffset = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        final var input = new SwapInput(original, hit.getDirection(), player.getDirection(), player.isShiftKeyDown(), hitOffset);
        final var result = Swaps.swap(input, player, pos);
        if (result.isEmpty()) {
            return InteractionResult.PASS;
        }

        final var swapped = result.get().state();
        changeLocks(level, pos, result.get());
        result.get().cost().ifPresent(item -> take(player, item));

        if (swapped != original) {
            level.setBlock(pos, swapped, UPDATE_FLAGS);
            PropSwapEvents.SWAPPED.invoker().onSwapped(player, level, pos, original, swapped);
        }

        PropSwapMode.touch(player);
        player.sendOverlayMessage(SwapMessages.text(result.get().message(), messages));
        return InteractionResult.SUCCESS;
    }

    private static void changeLocks(Level level, BlockPos pos, SwapResult result) {
        switch (result.lock()) {
            case LOCK -> LockedBlocks.lock(level, pos);
            case UNLOCK -> LockedBlocks.unlock(level, pos);
            case KEEP -> {}
        }
        result.alsoLocked().ifPresent(other -> LockedBlocks.lock(level, other));
    }

    // Takes one of the item from anywhere in the player's inventory
    private static void take(Player player, Item item) {
        final var inventory = player.getInventory();
        for (var slot = 0; slot < inventory.getContainerSize(); slot++) {
            final var stack = inventory.getItem(slot);
            if (stack.is(item)) {
                stack.shrink(1);
                return;
            }
        }
    }
}
