package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.core.actionbar.ActionBarMessages;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

import java.util.Map;
import java.util.Optional;

/**
 * A reminder that PropSwap's on, kept in the action bar (see {@link ActionBarMessages}) while the
 * player's holding a tool it works with.
 */
public final class PropSwapReminder {
    private PropSwapReminder() {}

    public static Optional<Component> message(ServerPlayer player, PropSwapConfig.Messages messages) {
        if (!PropSwapMode.isEnabled(player) || !holdingTool(player)) {
            return Optional.empty();
        }
        return Optional.of(messages.reminder().format(Map.of()));
    }

    private static boolean holdingTool(ServerPlayer player) {
        return PropSwapTool.isTool(player.getItemInHand(InteractionHand.MAIN_HAND))
            || PropSwapTool.isTool(player.getItemInHand(InteractionHand.OFF_HAND));
    }
}
