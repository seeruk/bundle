package dev.seeruk.bundle.propswap.swap;

import dev.seeruk.bundle.propswap.lock.LockedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Optional;

/**
 * The outcome of a {@link Swap}: everything it changes.
 *
 * @param state      The block state after the swap.
 * @param message    What the player's told about the swap.
 * @param lock       What happens to the block's lock (see {@link LockedBlocks}).
 * @param alsoLocked Another block to lock, e.g. the other half of a bed that was split.
 * @param cost       An item to take from the player's inventory, one of which they must have.
 */
public record SwapResult(
    BlockState state,
    SwapMessage message,
    Lock lock,
    Optional<BlockPos> alsoLocked,
    Optional<Item> cost
) {
    public SwapResult(BlockState state, SwapMessage message) {
        this(state, message, Lock.KEEP, Optional.empty(), Optional.empty());
    }

    public SwapResult locked() {
        return new SwapResult(state, message, Lock.LOCK, alsoLocked, cost);
    }

    public SwapResult unlocked() {
        return new SwapResult(state, message, Lock.UNLOCK, alsoLocked, cost);
    }

    public SwapResult alsoLocking(BlockPos pos) {
        return new SwapResult(state, message, lock, Optional.of(pos), cost);
    }

    public SwapResult costing(Item item) {
        return new SwapResult(state, message, lock, alsoLocked, Optional.of(item));
    }

    public enum Lock {
        KEEP,
        LOCK,
        UNLOCK
    }

    /**
     * A property was changed, with the same message as the debug stick
     * (e.g. {@code "lit" to true}).
     */
    public static <T extends Comparable<T>> SwapResult changed(BlockState state, Property<T> property) {
        return changed(state, property.getName(), property.getName(state.getValue(property)));
    }

    /**
     * Several properties were changed at once, with a made-up name in the debug stick's message
     * (e.g. {@code "sides" to none}).
     */
    public static SwapResult changed(BlockState state, String name, String value) {
        return new SwapResult(state, new SwapMessage.Changed(name, value));
    }

    /**
     * Moves a property to its next value, or its previous one if {@code backwards}, like the debug
     * stick does.
     */
    public static <T extends Comparable<T>> SwapResult cycled(BlockState state, Property<T> property, boolean backwards) {
        final var values = property.getPossibleValues();
        final var current = state.getValue(property);
        final var value = backwards
            ? Util.findPreviousInIterable(values, current)
            : Util.findNextInIterable(values, current);

        return changed(state.setValue(property, value), property);
    }
}
