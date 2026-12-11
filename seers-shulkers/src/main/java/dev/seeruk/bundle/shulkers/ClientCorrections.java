package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.shulkers.mixin.LivingEntityAccessor;
import net.minecraft.server.level.ServerPlayer;

/**
 * Puts right what players' clients show, when they've guessed wrong about what the server did.
 */
public final class ClientCorrections {
    private ClientCorrections() {}

    /**
     * Undoes a use of an item that the player's client has shown, but the server didn't do. They're
     * sent the items they really have, and whether they're really using one (e.g. a raised shield).
     */
    public static void undoItemUse(ServerPlayer player) {
        player.inventoryMenu.sendAllDataToRemote();

        // Forced, as the flags haven't changed on the server, so they wouldn't be sent otherwise
        final var flags = LivingEntityAccessor.getLivingEntityFlags();
        player.getEntityData().set(flags, player.getEntityData().get(flags), true);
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
