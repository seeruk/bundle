package dev.seeruk.bundle.shulkers;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Opens shulker boxes in players' inventories, without placing them.
 */
public final class ShulkerBoxOpening {
    // What Vanilla calls a placed shulker box that hasn't been named, whatever its colour
    private static final Component DEFAULT_TITLE = Component.translatable("container.shulkerBox");

    private ShulkerBoxOpening() {}

    /**
     * Whether the player can open what's in the slot. It has to be a shulker box in their inventory
     * that isn't open already. They can only have their inventory or another box open, with nothing
     * on the cursor, so nothing else they're using is closed.
     *
     * @param player The player to open it for.
     * @param slot   A slot in the player's open menu.
     */
    public static boolean canOpen(ServerPlayer player, Slot slot) {
        if (!(slot.container instanceof Inventory) || !player.containerMenu.getCarried().isEmpty()) {
            return false;
        }

        if (player.containerMenu instanceof OpenedBoxMenu menu) {
            return !menu.isBoxSlot(slot) && isOpenable(slot.getItem());
        }
        return player.containerMenu == player.inventoryMenu && isOpenable(slot.getItem());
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
     * Opens the shulker box in the given slot of the player's inventory, closing what they have
     * open. Counts towards their shulker boxes opened.
     *
     * @param player The player to open it for.
     * @param slot   The slot in their inventory of a box they can open (see {@link #canOpen}).
     */
    public static void open(ServerPlayer player, int slot) {
        // Closed without telling the client, as that would move the mouse back to the centre
        player.doCloseContainer();

        // The client will have shown the box being picked up
        player.inventoryMenu.sendAllDataToRemote();

        final var title = player.getInventory().getItem(slot).getOrDefault(DataComponents.CUSTOM_NAME, DEFAULT_TITLE);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, owner) -> new OpenedBoxMenu(id, player, new OpenedBox(inventory, slot)),
            title
        ));
        player.awardStat(Stats.OPEN_SHULKER_BOX);
    }
}
