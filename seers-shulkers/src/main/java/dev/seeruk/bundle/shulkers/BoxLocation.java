package dev.seeruk.bundle.shulkers;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Where a shulker box that's open as an item is.
 *
 * @param container What the box is in (e.g. the player's inventory).
 * @param slot      The box's slot in the container.
 */
public record BoxLocation(Container container, int slot) {
    /**
     * Returns the location of what's in a menu's slot.
     */
    public static BoxLocation of(Slot slot) {
        return new BoxLocation(slot.container, slot.getContainerSlot());
    }

    /**
     * Returns what's there now.
     */
    public ItemStack item() {
        return container.getItem(slot);
    }

    /**
     * Whether a click in a menu would move what's here.
     *
     * @param menu           The menu that's clicked.
     * @param inventory      The inventory of the player clicking.
     * @param slotIndex      The index of the menu's slot that's clicked.
     * @param buttonNum      The mouse button, or which slot to swap with.
     * @param containerInput The kind of click.
     */
    public boolean isMovedBy(
        AbstractContainerMenu menu,
        Inventory inventory,
        int slotIndex,
        int buttonNum,
        ContainerInput containerInput
    ) {
        // Swaps with a hotbar slot or the off hand, where the button is the slot in the inventory
        if (containerInput == ContainerInput.SWAP && equals(new BoxLocation(inventory, buttonNum))) {
            return true;
        }

        // Clicks outside of the screen have a negative slot
        return slotIndex >= 0 && equals(of(menu.getSlot(slotIndex)));
    }
}
