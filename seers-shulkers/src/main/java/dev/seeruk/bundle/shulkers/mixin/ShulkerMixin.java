package dev.seeruk.bundle.shulkers.mixin;

import dev.seeruk.bundle.shulkers.ShulkerEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Fires {@link ShulkerEvents#USED} when a player uses a hand on a shulker.
 */
@Mixin(Shulker.class)
abstract class ShulkerMixin extends AbstractGolem {
    protected ShulkerMixin(EntityType<? extends AbstractGolem> type, Level level) {
        super(type, level);
    }

    // Vanilla's shulkers don't override this, so there's nothing to inject into
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            final var result = ShulkerEvents.USED.invoker().onUsed(serverPlayer, hand, (Shulker) (Object) this);
            if (result != InteractionResult.PASS) {
                return result;
            }
        }
        return super.mobInteract(player, hand);
    }
}
