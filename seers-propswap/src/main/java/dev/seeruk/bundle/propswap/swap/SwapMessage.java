package dev.seeruk.bundle.propswap.swap;

import net.minecraft.world.item.Item;

/**
 * What a {@link SwapResult} tells the player.
 */
public sealed interface SwapMessage {
    /**
     * Properties were changed, told as the debug stick tells them (e.g. {@code "lit" to true}).
     *
     * @param property The property's name, or a made-up name for several (e.g. {@code sides}).
     * @param value    Its new value.
     */
    record Changed(String property, String value) implements SwapMessage {}

    /**
     * A wall's post wasn't removed, as the wall would have had nothing left.
     */
    record WallNeedsPostOrSide() implements SwapMessage {}

    /**
     * A bed wasn't split, as the player has no bed of the same kind to pay with.
     *
     * @param bed The kind of bed needed.
     */
    record BedNeeded(Item bed) implements SwapMessage {}

    /**
     * A bed was split.
     */
    record BedSplit() implements SwapMessage {}
}
