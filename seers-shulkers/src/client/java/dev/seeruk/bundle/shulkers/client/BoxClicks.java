package dev.seeruk.bundle.shulkers.client;

import dev.seeruk.bundle.shulkers.ShulkerBoxOpening;
import dev.seeruk.bundle.shulkers.network.OpenBoxPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.OptionalInt;
import java.util.stream.IntStream;

/**
 * Clicks on shulker boxes that Vanilla's client would get wrong, as it doesn't know that they can
 * be opened without placing them.
 */
public final class BoxClicks {
    private BoxClicks() {}

    /**
     * Whether only the server should handle a click, as it opens a box, or would move the open one.
     * The client would show the box being picked up or moved until the server corrected it.
     *
     * @param player         The player clicking.
     * @param menu           The menu that's clicked.
     * @param slotIndex      The index of the menu's slot that's clicked.
     * @param buttonNum      The mouse button, or which slot to swap with.
     * @param containerInput The kind of click.
     */
    public static boolean isOnlyForServer(
        LocalPlayer player,
        AbstractContainerMenu menu,
        int slotIndex,
        int buttonNum,
        ContainerInput containerInput
    ) {
        if (!ServerSettings.opening()) {
            return false;
        }

        final var openedBox = OpenedBoxScreen.locationInInventory(player, menu);
        if (openedBox.isPresent()
            && openedBox.get().isMovedBy(menu, player.getInventory(), slotIndex, buttonNum, containerInput)) {
            return true;
        }

        // Clicks outside of the screen have a negative slot
        return slotIndex >= 0
            && isClickOnOpenableBox(menu, menu.getSlot(slotIndex), buttonNum, containerInput)
            && opensFrom(player, menu, menu.getSlot(slotIndex));
    }

    /**
     * Asks the server to open the box in a slot of the creative mode inventory, if it's clicked to
     * open it.
     *
     * @param player         The player clicking.
     * @param menu           The creative mode inventory's menu.
     * @param slot           The slot that's clicked.
     * @param buttonNum      The mouse button.
     * @param containerInput The kind of click.
     * @return Whether the server was asked to open a box.
     */
    public static boolean openFromCreativeInventory(
        LocalPlayer player,
        AbstractContainerMenu menu,
        Slot slot,
        int buttonNum,
        ContainerInput containerInput
    ) {
        if (!ServerSettings.opening() || !isClickOnOpenableBox(menu, slot, buttonNum, containerInput)) {
            return false;
        }

        final var inventorySlot = inventorySlotOf(player, slot.getItem());
        if (inventorySlot.isEmpty()) {
            return false;
        }

        ClientPlayNetworking.send(new OpenBoxPayload(inventorySlot.getAsInt()));
        return true;
    }

    private static boolean isClickOnOpenableBox(
        AbstractContainerMenu menu,
        Slot slot,
        int buttonNum,
        ContainerInput containerInput
    ) {
        return ShulkerBoxOpening.isOpeningClick(buttonNum, containerInput)
            && menu.getCarried().isEmpty()
            && ShulkerBoxOpening.isOpenable(slot.getItem());
    }

    // Whether the server opens boxes in the menu's slot
    private static boolean opensFrom(LocalPlayer player, AbstractContainerMenu menu, Slot slot) {
        if (menu instanceof ChestMenu) {
            return isEnderChest();
        }
        return slot.container == player.getInventory()
            && (menu == player.inventoryMenu || OpenedBoxScreen.isOpenedBox(menu));
    }

    // Clients can only tell ender chests from other chests by their title. If it's wrong, the
    // server handles the click as usual, so the box is only picked up a little later.
    private static boolean isEnderChest() {
        final var screen = Minecraft.getInstance().gui.screen();
        return screen != null
            && screen.getTitle().getContents() instanceof TranslatableContents title
            && title.getKey().equals("container.enderchest");
    }

    // Found by the item itself, as the creative mode inventory numbers its slots differently. Items
    // that aren't the player's yet (e.g. in the other tabs) aren't found.
    private static OptionalInt inventorySlotOf(LocalPlayer player, ItemStack item) {
        final var inventory = player.getInventory();
        return IntStream.range(0, inventory.getContainerSize())
            .filter(slot -> inventory.getItem(slot) == item)
            .findFirst();
    }
}
