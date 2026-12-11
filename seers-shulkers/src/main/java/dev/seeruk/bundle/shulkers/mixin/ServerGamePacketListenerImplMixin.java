package dev.seeruk.bundle.shulkers.mixin;

import dev.seeruk.bundle.shulkers.PlayerClientEvents;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires {@link PlayerClientEvents#TICK_ENDED} when a player's client says its tick has ended.
 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleClientTickEnd", at = @At("TAIL"))
    private void shulkers$clientTickEnded(ServerboundClientTickEndPacket packet, CallbackInfo ci) {
        PlayerClientEvents.TICK_ENDED.invoker().onTickEnded(player);
    }
}
