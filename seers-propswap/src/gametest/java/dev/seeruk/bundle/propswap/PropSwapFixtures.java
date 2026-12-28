package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared helpers for PropSwap's GameTests.
 */
public final class PropSwapFixtures {
    /**
     * Where tests put the block they're testing.
     */
    public static final BlockPos POS = new BlockPos(1, 1, 1);

    /**
     * The shipped config's messages.
     */
    public static final PropSwapConfig.Messages MESSAGES =
        DistConfigs.read(SeersPropSwap.MOD_ID, ModConfig.CONFIG, PropSwapConfig.CODEC).messages();

    private PropSwapFixtures() {}

    /**
     * A survival player holding the given tool, with PropSwap enabled.
     */
    @SuppressWarnings("removal")
    public static ServerPlayer player(GameTestHelper helper, Item tool) {
        final var player = helper.makeMockServerPlayerInLevel();
        // Vanilla's mock player is in creative by default
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
        PropSwapMode.enable(player);
        return player;
    }

    /**
     * Uses the player's main hand on top of the block at {@link #POS}, via Fabric's event.
     */
    public static InteractionResult use(GameTestHelper helper, ServerPlayer player) {
        return use(helper, player, Direction.UP);
    }

    /**
     * Uses the player's main hand on a face of the block at {@link #POS}, via Fabric's event.
     */
    public static InteractionResult use(GameTestHelper helper, ServerPlayer player, Direction face) {
        return use(helper, player, face, new Vec3(0.5, 0.5, 0.5));
    }

    /**
     * Uses the player's main hand on a face of the block at {@link #POS} at the given block-local
     * hit offset, via Fabric's event.
     */
    public static InteractionResult use(GameTestHelper helper, ServerPlayer player, Direction face, Vec3 hitOffset) {
        final var pos = helper.absolutePos(POS);
        final var hit = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(hitOffset), face, pos, false);
        return UseBlockCallback.EVENT.invoker().interact(player, helper.getLevel(), InteractionHand.MAIN_HAND, hit);
    }
}
