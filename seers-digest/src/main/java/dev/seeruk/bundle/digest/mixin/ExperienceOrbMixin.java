package dev.seeruk.bundle.digest.mixin;

import dev.seeruk.bundle.digest.ExperienceEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires {@link ExperienceEvents#ORB_PICKED_UP} when a player picks up an experience orb.
 */
@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
    @Shadow
    public abstract int getValue();

    // After the pickup delay's checked, so only orbs the player really takes count
    @Inject(
        method = "playerTouch",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;repairPlayerItems(Lnet/minecraft/server/level/ServerPlayer;I)I"
        )
    )
    private void digest$pickedUp(Player player, CallbackInfo ci) {
        ExperienceEvents.ORB_PICKED_UP.invoker().onOrbPickedUp((ServerPlayer) player, getValue());
    }
}
