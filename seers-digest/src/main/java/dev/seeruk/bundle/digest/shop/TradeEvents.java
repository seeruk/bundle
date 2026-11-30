package dev.seeruk.bundle.digest.shop;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;

/**
 * Events about merchants' trades, fired from Digest's mixins.
 */
public final class TradeEvents {
    /**
     * Fired when a trade's result is put in a merchant's result slot, for the player to take. Each
     * listener can replace it, and is given what the one before it returned.
     */
    public static final Event<Result> RESULT = EventFactory.createArrayBacked(
        Result.class,
        listeners -> (merchant, result) -> {
            var current = result;
            for (final var listener : listeners) {
                current = listener.modify(merchant, current);
            }
            return current;
        }
    );

    private TradeEvents() {}

    @FunctionalInterface
    public interface Result {
        /**
         * @param merchant Who the trade is with.
         * @param result   What the trade gives.
         * @return What the trade gives instead, or {@code result} as it is.
         */
        ItemStack modify(Merchant merchant, ItemStack result);
    }
}
