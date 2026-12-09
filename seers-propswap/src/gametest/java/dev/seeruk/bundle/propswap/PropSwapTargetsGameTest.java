package dev.seeruk.bundle.propswap;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class PropSwapTargetsGameTest {
    @GameTest
    public void supportsRightToolOnSupportedBlock(GameTestHelper helper) {
        helper.assertTrue(
            PropSwapTargets.supports(new ItemStack(Items.IRON_AXE), Blocks.OAK_LOG.defaultBlockState()),
            "Axe on a log wasn't supported"
        );
        helper.assertTrue(
            PropSwapTargets.supports(new ItemStack(Items.IRON_PICKAXE), Blocks.COBBLESTONE_WALL.defaultBlockState()),
            "Pickaxe on a wall wasn't supported"
        );
        helper.succeed();
    }

    @GameTest
    public void ignoresWrongToolOrUnsupportedBlock(GameTestHelper helper) {
        // Dirt can be dug with a shovel, but there's nothing for PropSwap to change
        helper.assertFalse(
            PropSwapTargets.supports(new ItemStack(Items.IRON_SHOVEL), Blocks.DIRT.defaultBlockState()),
            "Shovel on dirt was supported"
        );
        helper.assertFalse(
            PropSwapTargets.supports(new ItemStack(Items.IRON_PICKAXE), Blocks.OAK_LOG.defaultBlockState()),
            "Pickaxe on a log was supported"
        );
        helper.assertFalse(
            PropSwapTargets.supports(new ItemStack(Items.STICK), Blocks.OAK_LOG.defaultBlockState()),
            "Stick on a log was supported"
        );
        helper.succeed();
    }

    @GameTest
    public void itemThatCountsAsSeveralToolsWorksAsEach(GameTestHelper helper) {
        // The GameTest data pack tags tridents as both axes and pickaxes, like a modded paxel
        final var trident = new ItemStack(Items.TRIDENT);

        helper.assertTrue(
            PropSwapTargets.supports(trident, Blocks.OAK_LOG.defaultBlockState()),
            "Didn't work as an axe"
        );
        helper.assertTrue(
            PropSwapTargets.supports(trident, Blocks.COBBLESTONE_WALL.defaultBlockState()),
            "Didn't work as a pickaxe"
        );
        helper.succeed();
    }
}
