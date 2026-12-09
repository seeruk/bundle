package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.propswap.swap.Swaps;
import eu.pb4.common.protection.api.CommonProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Whether PropSwap should act on a block, on the server or the client.
 */
public final class PropSwapTargets {
    private PropSwapTargets() {}

    /**
     * Whether the given item is a tool that can change the block, and a swap supports it.
     */
    public static boolean supports(ItemStack stack, BlockState state) {
        return PropSwapTool.canChange(stack, state) && Swaps.supports(state);
    }

    /**
     * {@link #supports}, plus whether the player can build, and whether protection mods (e.g.
     * claims) let them break and place blocks there. Changing a block is treated as breaking it
     * and placing it again, so a claim that allows only one of them doesn't allow PropSwapping.
     * Protection mods usually only protect blocks on the server, so on the client this can allow
     * what the server then refuses.
     */
    public static boolean allowed(Player player, ItemStack stack, BlockState state, BlockPos pos) {
        return supports(stack, state)
            && player.mayBuild()
            && CommonProtection.canBreakBlock(player.level(), pos, player.nameAndId(), player)
            && CommonProtection.canPlaceBlock(player.level(), pos, player.nameAndId(), player);
    }
}
