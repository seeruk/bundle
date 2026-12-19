package dev.seeruk.bundle.core.player;

import dev.seeruk.bundle.core.mixin.LivingEntityAccessor;
import net.minecraft.network.protocol.game.ClientboundCooldownPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Puts right what players' clients show, when they've guessed wrong about what the server did.
 */
public final class ClientCorrections {
    private ClientCorrections() {}

    /**
     * Undoes a use of an item that the player's client has shown, but the server didn't do. They're
     * sent the items they really have, whether they're really using one (e.g. a raised shield), and
     * that items in their hands aren't cooling down (e.g. an ender pearl they didn't really throw),
     * unless they really are.
     */
    public static void undoItemUse(ServerPlayer player) {
        player.inventoryMenu.sendAllDataToRemote();

        // Forced, as the flags haven't changed on the server, so they wouldn't be sent otherwise
        final var flags = LivingEntityAccessor.getLivingEntityFlags();
        player.getEntityData().set(flags, player.getEntityData().get(flags), true);

        for (final var hand : InteractionHand.values()) {
            endClientCooldownUnlessServerHasOne(player, player.getItemInHand(hand));
        }
    }

    // Tells the player's client the item isn't cooling down (a cooldown of 0 ends one), unless it
    // is on the server
    private static void endClientCooldownUnlessServerHasOne(ServerPlayer player, ItemStack stack) {
        final var cooldowns = player.getCooldowns();
        if (stack.isEmpty() || cooldowns.isOnCooldown(stack)) {
            return;
        }
        player.connection.send(new ClientboundCooldownPacket(cooldowns.getCooldownGroup(stack), 0));
    }

    /**
     * Sends the player what's really in a slot of their inventory, whatever screen they have open.
     *
     * @param player The player to send it to.
     * @param slot   The slot in their inventory.
     */
    public static void sendSlot(ServerPlayer player, int slot) {
        player.connection.send(player.getInventory().createInventoryUpdatePacket(slot));
    }
}
