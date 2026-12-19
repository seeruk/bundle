package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.core.player.ClientCorrections;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The screen of a shulker box that a player has open as an item, without placing it. It's Vanilla's
 * shulker box screen to the player, so no client mod is needed.
 */
public final class OpenedBoxMenu extends ShulkerBoxMenu {
    private final ServerPlayer player;
    private final OpenedBox box;
    private final @Nullable EnderChestBlockEntity openedFrom;

    // The box's contents that the client was last sent
    private ItemContainerContents sentContents;

    /**
     * @param containerId The menu's ID for the player.
     * @param player      The player who has the box open.
     * @param box         The box that's open.
     * @param openedFrom  The ender chest block whose screen the player opened the box from, even if
     *                    they've switched boxes since, or null if there isn't one.
     */
    OpenedBoxMenu(int containerId, ServerPlayer player, OpenedBox box, @Nullable EnderChestBlockEntity openedFrom) {
        super(containerId, player.getInventory(), box);
        this.player = player;
        this.box = box;
        this.openedFrom = openedFrom;
        this.sentContents = box.contents();
    }

    /**
     * Whether the slot is the one that the open box is in.
     */
    boolean isBoxSlot(Slot slot) {
        return box.location().equals(BoxLocation.of(slot));
    }

    /**
     * Returns the ender chest block whose screen the player opened the box from, even if they've
     * switched boxes since, or null if there isn't one.
     */
    @Nullable EnderChestBlockEntity openedFrom() {
        return openedFrom;
    }

    // Ignores clicks that would move the open box
    @Override
    public void clicked(int slotIndex, int buttonNum, @NonNull ContainerInput containerInput, @NonNull Player player) {
        if (box.location().isMovedBy(this, player.getInventory(), slotIndex, buttonNum, containerInput)) {
            // The client might have shown the box swapping with the off hand, which isn't one of
            // this screen's slots, so Vanilla doesn't correct it
            ClientCorrections.sendSlot(this.player, Inventory.SLOT_OFFHAND);
            return;
        }
        super.clicked(slotIndex, buttonNum, containerInput, player);
    }

    // Stops double-clicks from picking up the open box, if something lets boxes stack
    @Override
    public boolean canTakeItemForPickAll(@NonNull ItemStack carried, @NonNull Slot slot) {
        return !isBoxSlot(slot) && super.canTakeItemForPickAll(carried, slot);
    }

    // Sends the box's new contents before Vanilla does. Vanilla would send them as a change to this
    // screen, and then resend the whole screen if the client had clicked again before hearing about
    // it. With lag, that makes items flicker and loses clicks.
    @Override
    public void broadcastChanges() {
        if (!box.contents().equals(sentContents)) {
            sendContents();
        }
        super.broadcastChanges();
    }

    private void sendContents() {
        sentContents = box.contents();

        // Only a box in the main part of the inventory is shown in this screen. Vanilla sends a box
        // in the off hand once this screen's closed, and one in the ender chest the next time that
        // the ender chest is opened.
        final var location = box.location();
        findSlot(location.container(), location.slot()).ifPresent(index -> {
            ClientCorrections.sendSlot(player, location.slot());
            setRemoteSlot(index, getSlot(index).getItem());
        });
    }
}
