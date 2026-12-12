package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.shulkers.mixin.PlayerEnderChestContainerAccessor;
import dev.seeruk.bundle.shulkers.network.ShulkersNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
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

    private static final Component ENDER_CHEST_TITLE = Component.translatable("container.enderchest");

    private ShulkerBoxOpening() {}

    /**
     * Whether the player can open what's in the slot. It has to be a shulker box that's in their
     * inventory or ender chest, and that they don't already have open. Opening it closes their
     * screen, so they can only have their inventory, ender chest, or another box open, and they
     * can't have anything on the cursor.
     *
     * @param player The player to open it for.
     * @param slot   The slot it's in, which doesn't have to be in their open menu.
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

    /**
     * Whether it's the kind of click that opens a shulker box, whatever was clicked.
     *
     * @param buttonNum      The mouse button.
     * @param containerInput The kind of click.
     */
    public static boolean isOpeningClick(int buttonNum, ContainerInput containerInput) {
        return containerInput == ContainerInput.PICKUP
            && buttonNum == AbstractContainerMenu.CONTAINER_CLICK_SECONDARY;
    }

    /**
     * Whether the item is a shulker box that can be opened without placing it.
     */
    public static boolean isOpenable(ItemStack stack) {
        // Stacked boxes can't be opened, as they'd all get what's put in one of them. Locked boxes
        // need their key, and loot is only rolled when a box is placed, so those are left alone.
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
        final var openedFrom = openedFrom(player);
        closeWithoutTellingClient(player);

        final var location = BoxLocation.of(slot);
        final var isInEnderChest = location.container() == player.getEnderChestInventory();
        final var box = new OpenedBox(player, location, isInEnderChest ? openedFrom : null);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, owner) -> new OpenedBoxMenu(id, player, box, openedFrom),
            slot.getItem().getOrDefault(DataComponents.CUSTOM_NAME, DEFAULT_TITLE)
        ));
        ShulkersNetworking.sendOpenedBox(player, location);
        player.awardStat(Stats.OPEN_SHULKER_BOX);
    }

    // The ender chest block whose screen the player has open, or opened their box from. It's null
    // if there isn't one, e.g. if another mod opened their ender chest with a command.
    private static @Nullable EnderChestBlockEntity openedFrom(ServerPlayer player) {
        if (player.containerMenu instanceof OpenedBoxMenu menu) {
            return menu.openedFrom();
        }
        return ((PlayerEnderChestContainerAccessor) player.getEnderChestInventory()).getActiveChest();
    }

    /**
     * Closes the player's open shulker box, and goes back to the ender chest or inventory that they
     * opened it from. If the ender chest is broken or too far away, it only closes the box. Their
     * client has to have the client part to show the inventory.
     *
     * @param player The player to go back for.
     * @param menu   The box they have open.
     */
    public static void goBack(ServerPlayer player, OpenedBoxMenu menu) {
        final var enderChest = menu.openedFrom();
        if (enderChest != null && !enderChest.stillValid(player)) {
            player.closeContainer();
            return;
        }

        closeWithoutTellingClient(player);
        if (enderChest == null) {
            ShulkersNetworking.showInventory(player);
        } else {
            openEnderChest(player, enderChest);
        }
    }

    // Telling the client would move the mouse back to the centre. It's sent the whole inventory
    // instead, in case it's shown a box being picked up. That also has to happen before the
    // inventory's shown again, as a client in creative mode sends back what it shows.
    private static void closeWithoutTellingClient(ServerPlayer player) {
        player.doCloseContainer();
        player.inventoryMenu.sendAllDataToRemote();
    }

    // As Vanilla does when a player uses one, but without angering piglins or counting it as
    // opened, as the player hasn't left it
    private static void openEnderChest(ServerPlayer player, EnderChestBlockEntity enderChest) {
        final var contents = player.getEnderChestInventory();
        contents.setActiveChest(enderChest);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, owner) -> ChestMenu.threeRows(id, inventory, contents),
            ENDER_CHEST_TITLE
        ));
    }
}
