package dev.seeruk.bundle.shulkers.client.mixin;

import dev.seeruk.bundle.shulkers.client.BoxClicks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets shulker boxes be opened from the creative mode inventory, which doesn't tell the server
 * about players' clicks.
 */
@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeModeInventoryScreenMixin {
    // Whether the server's been asked to open a box, which replaces this screen. If the server
    // refuses (e.g. as the box has just changed), this screen has to be reopened to click again.
    @Unique
    private boolean shulkers$isOpeningBox = false;

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void shulkers$openBox(
        @Nullable SlotWidget widget,
        int slotIndex,
        int buttonNum,
        ContainerInput containerInput,
        CallbackInfo ci
    ) {
        // Opening the box clears the cursor, so anything picked up in the meantime would be lost
        if (shulkers$isOpeningBox) {
            ci.cancel();
            return;
        }

        final var screen = (CreativeModeInventoryScreen) (Object) this;
        final var player = Minecraft.getInstance().player;

        // Clicks outside of the screen have no slot
        if (widget == null || player == null) {
            return;
        }

        if (BoxClicks.openFromCreativeInventory(
            player, screen.getMenu(), widget.slot(), buttonNum, containerInput)) {
            shulkers$isOpeningBox = true;
            ci.cancel();
        }
    }
}
