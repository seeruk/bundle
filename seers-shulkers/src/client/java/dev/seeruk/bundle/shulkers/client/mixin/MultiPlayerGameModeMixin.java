package dev.seeruk.bundle.shulkers.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.seeruk.bundle.shulkers.client.BoxClicks;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Stops the client from showing what it thinks a click on a shulker box does, if only the server
 * knows. The click is still sent.
 */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @WrapWithCondition(
        method = "handleContainerInput",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V"
        )
    )
    private boolean shulkers$showsClick(
        AbstractContainerMenu menu,
        int slotIndex,
        int buttonNum,
        ContainerInput containerInput,
        Player player
    ) {
        return !(player instanceof LocalPlayer localPlayer)
            || !BoxClicks.isOnlyForServer(localPlayer, menu, slotIndex, buttonNum, containerInput);
    }
}
