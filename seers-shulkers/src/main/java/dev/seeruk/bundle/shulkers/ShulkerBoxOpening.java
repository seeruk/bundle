package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.shulkers.mixin.PlayerEnderChestContainerAccessor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Opens shulker boxes in players' inventories and ender chests, without placing them.
 */
public final class ShulkerBoxOpening {
    // What Vanilla calls a placed shulker box that hasn't been named, whatever its colour
    private static final Component DEFAULT_TITLE = Component.translatable("container.shulkerBox");

    private ShulkerBoxOpening() {}

    /**
     * Whether the player can open what's in the slot. It has to be a shulker box that's in their
     * inventory or ender chest, and that they don't already have open. Opening it closes their
     * screen, so they can only have their inventory, ender chest, or another box open, and they
     * can't have anything on the cursor.
     *
     * @param player The player to open it for.
     * @param slot   A slot in the player's open menu.
     */
    public static boolean canOpen(ServerPlayer player, Slot slot) {
        final var menu = player.containerMenu;
        if (!menu.getCarried().isEmpty() || !canClose(player, menu) || !isOwnSlot(player, slot)) {
            return false;
        }

        final var isAlreadyOpen = menu instanceof OpenedBoxMenu openedBox && openedBox.isBoxSlot(slot);
        return !isAlreadyOpen && isOpenable(slot.getItem());
    }

    private static boolean canClose(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu instanceof ChestMenu chest) {
            return chest.getContainer() == player.getEnderChestInventory();
        }
        return menu == player.inventoryMenu || menu instanceof OpenedBoxMenu;
    }

    // Screens have other slots too (e.g. the crafting grid)
    private static boolean isOwnSlot(ServerPlayer player, Slot slot) {
        return slot.container == player.getInventory() || slot.container == player.getEnderChestInventory();
    }

    // Stacked boxes can't be opened, as they'd all get what's put in one of them. Locked boxes need
    // their key, and loot is only rolled when a box is placed, so those are left alone too.
    private static boolean isOpenable(ItemStack stack) {
        return stack.is(ItemTags.SHULKER_BOXES)
            && stack.getCount() == 1
            && !stack.has(DataComponents.LOCK)
            && !stack.has(DataComponents.CONTAINER_LOOT);
    }

    /**
     * Opens the shulker box in the slot, closing what the player has open. Counts towards their
     * shulker boxes opened.
     *
     * @param player The player to open it for.
     * @param slot   The slot of a box they can open (see {@link #canOpen}).
     */
    public static void open(ServerPlayer player, Slot slot) {
        // Vanilla forgets which ender chest it was once its screen is closed
        final var enderChest = enderChestOf(player, slot);

        // Closed without telling the client, as that would move the mouse back to the centre
        player.doCloseContainer();

        // The client will have shown the box being picked up
        player.inventoryMenu.sendAllDataToRemote();

        final var box = new OpenedBox(player, slot.container, slot.getContainerSlot(), enderChest);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, owner) -> new OpenedBoxMenu(id, player, box),
            slot.getItem().getOrDefault(DataComponents.CUSTOM_NAME, DEFAULT_TITLE)
        ));
        player.awardStat(Stats.OPEN_SHULKER_BOX);
    }

    // The ender chest block that the player opened to get to the slot, or null if it's in their
    // inventory. It's also null if another mod opened their ender chest without a block (e.g. with
    // a command).
    private static @Nullable EnderChestBlockEntity enderChestOf(ServerPlayer player, Slot slot) {
        if (slot.container != player.getEnderChestInventory()) {
            return null;
        }
        return ((PlayerEnderChestContainerAccessor) slot.container).getActiveChest();
    }
}
