package dev.seeruk.bundle.shulkers;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.monster.Shulker;

/**
 * Events about shulkers, fired from this mod's mixins.
 */
public final class ShulkerEvents {
    /**
     * Fired when a player uses a hand on a shulker, if Vanilla hasn't already handled it (e.g. by
     * naming the shulker with a name tag). Listeners are called until one returns something other
     * than {@link InteractionResult#PASS}, which is then the result of the use.
     */
    public static final Event<Used> USED = EventFactory.createArrayBacked(
        Used.class,
        listeners -> (player, hand, shulker) -> {
            for (final var listener : listeners) {
                final var result = listener.onUsed(player, hand, shulker);
                if (result != InteractionResult.PASS) {
                    return result;
                }
            }
            return InteractionResult.PASS;
        }
    );

    private ShulkerEvents() {}

    @FunctionalInterface
    public interface Used {
        /**
         * @param player  The player using their hand.
         * @param hand    The hand they're using.
         * @param shulker The shulker they're using it on.
         * @return A success if the listener handled the use, or {@link InteractionResult#PASS} if
         *     not. Vanilla treats a {@link InteractionResult#FAIL} the same as a pass.
         */
        InteractionResult onUsed(ServerPlayer player, InteractionHand hand, Shulker shulker);
    }
}
