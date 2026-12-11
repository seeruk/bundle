package dev.seeruk.bundle.shulkers.mixin;

import dev.seeruk.bundle.shulkers.PlayerClientEvents;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires {@link PlayerClientEvents} for what players' clients send.
 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleClientTickEnd", at = @At("TAIL"))
    private void shulkers$clientTickEnded(ServerboundClientTickEndPacket packet, CallbackInfo ci) {
        PlayerClientEvents.TICK_ENDED.invoker().onTickEnded(player);
    }

    // Before the click is handled, as afterwards Vanilla records what the client's showing against
    // whichever menu is open by then, which is wrong if a listener opens another one
    @Inject(
        method = "handleContainerClick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;suppressRemoteUpdates()V"
        ),
        cancellable = true
    )
    private void shulkers$slotClicked(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        // Clicks outside of the screen have a negative slot
        if (packet.slotNum() < 0) {
            return;
        }

        final var slot = player.containerMenu.getSlot(packet.slotNum());
        final var listeners = PlayerClientEvents.SLOT_CLICKED.invoker();
        if (listeners.onSlotClicked(player, slot, packet.buttonNum(), packet.containerInput())) {
            ci.cancel();
        }
    }

    @Inject(
        method = "handleContainerClose",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;doCloseContainer()V")
    )
    private void shulkers$menuClosing(ServerboundContainerClosePacket packet, CallbackInfo ci) {
        PlayerClientEvents.MENU_CLOSING.invoker().onMenuClosing(player, packet.getContainerId());
    }
}
