package dev.seeruk.bundle.itemtext;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Finds the item a player wants to edit the text of.
 */
public final class EditableItem {
    private EditableItem() {}

    /**
     * The item in the player's main hand, if they're allowed to edit it.
     *
     * @param player   The player editing the item.
     * @param messages The config's messages.
     * @param refusal  Given the reason, to tell the player, if they can't edit their item.
     */
    public static Optional<ItemStack> inMainHand(
        ServerPlayer player,
        ItemTextConfig.Messages messages,
        Consumer<Component> refusal
    ) {
        if (player.isSpectator()) {
            refusal.accept(messages.spectating().format(Map.of()));
            return Optional.empty();
        }

        final var stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            refusal.accept(messages.noItem().format(Map.of()));
            return Optional.empty();
        }

        return Optional.of(stack);
    }
}
