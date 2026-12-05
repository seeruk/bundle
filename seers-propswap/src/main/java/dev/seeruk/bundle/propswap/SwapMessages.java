package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.propswap.swap.SwapMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

/**
 * Turns what swaps tell players into text, using the config's messages.
 */
public final class SwapMessages {
    private SwapMessages() {}

    public static Component text(SwapMessage message, PropSwapConfig.Messages messages) {
        return switch (message) {
            case SwapMessage.Changed changed ->
                Component.translatable("item.minecraft.debug_stick.update", changed.property(), changed.value());
            case SwapMessage.WallNeedsPostOrSide _ -> messages.wallNeedsPostOrSide().format(Map.of());
            case SwapMessage.BedNeeded needed ->
                messages.bedNeeded().format(Map.of("bed", new ItemStack(needed.bed()).getHoverName()));
            case SwapMessage.BedSplit _ -> messages.bedSplit().format(Map.of());
        };
    }
}
