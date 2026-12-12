package dev.seeruk.bundle.shulkers.client;

import dev.seeruk.bundle.shulkers.BoxLocation;
import dev.seeruk.bundle.shulkers.network.GoBackPayload;
import dev.seeruk.bundle.shulkers.network.OpenedBoxPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * The screen of a shulker box that's open as an item. It's Vanilla's shulker box screen, so this
 * keeps track of which one it is.
 */
final class OpenedBoxScreen {
    // The menu of the last box that was opened. It's kept after the box is closed, which is safe,
    // as each box that's opened gets a menu of its own.
    private static @Nullable AbstractContainerMenu boxMenu;
    private static Optional<Integer> inventorySlot = Optional.empty();

    // Whether the server's been asked to go back from the box, but hasn't yet
    private static boolean goingBack = false;

    private OpenedBoxScreen() {}

    /**
     * Remembers that the menu the player has open is a shulker box that's open as an item.
     */
    static void rememberBox(LocalPlayer player, OpenedBoxPayload box) {
        if (player.containerMenu.containerId != box.containerId()) {
            return;
        }

        boxMenu = player.containerMenu;
        inventorySlot = box.inventorySlot();
        goingBack = false;
    }

    static void forgetBox() {
        boxMenu = null;
        inventorySlot = Optional.empty();
        goingBack = false;
    }

    /**
     * Whether the menu is a shulker box that's open as an item.
     */
    static boolean isOpenedBox(AbstractContainerMenu menu) {
        return menu == boxMenu;
    }

    /**
     * Returns where the menu's shulker box is, if it's open as an item in the player's inventory.
     */
    static Optional<BoxLocation> locationInInventory(LocalPlayer player, AbstractContainerMenu menu) {
        if (!isOpenedBox(menu)) {
            return Optional.empty();
        }
        return inventorySlot.map(slot -> new BoxLocation(player.getInventory(), slot));
    }

    /**
     * Asks the server to go back from the box if Escape is pressed. While waiting for it, keys that
     * would close the screen are ignored, as the server might have opened another one by then.
     *
     * @return Whether the screen should handle the key as usual.
     */
    static boolean goBackIfEscape(Screen screen, KeyEvent key) {
        if (!(screen instanceof AbstractContainerScreen<?> boxScreen) || !isOpenedBox(boxScreen.getMenu())) {
            return true;
        }

        if (goingBack) {
            return !key.isEscape() && !Minecraft.getInstance().options.keyInventory.matches(key);
        }

        if (!key.isEscape()) {
            return true;
        }

        goingBack = true;
        ClientPlayNetworking.send(new GoBackPayload());
        return false;
    }

    /**
     * Shows the player's inventory instead of the box. Does nothing if the box isn't open any more.
     */
    static void showInventory(Minecraft minecraft) {
        final var player = minecraft.player;
        if (player == null || !isOpenedBox(player.containerMenu)) {
            return;
        }

        // Not closed first, as that would move the mouse back to the centre
        minecraft.gui.setScreen(inventoryScreen(minecraft, player));
    }

    // The same screen as Vanilla's inventory key opens
    private static Screen inventoryScreen(Minecraft minecraft, LocalPlayer player) {
        if (player.hasInfiniteMaterials()) {
            final var showOperatorItems = minecraft.options.operatorItemsTab().get();
            return new CreativeModeInventoryScreen(player, player.connection.enabledFeatures(), showOperatorItems);
        }
        return new InventoryScreen(player);
    }
}
