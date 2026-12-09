package dev.seeruk.bundle.disposal;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;
import java.util.stream.Stream;

/**
 * Utilities for counting items.
 */
final class ItemCounts {
    private ItemCounts() {}

    /**
     * How many items the stacks hold, counting everything stored inside them too (e.g. in a
     * shulker box or a bundle), however deep. It's at most {@link Integer#MAX_VALUE}, as admins
     * can nest big enough stacks to pass it.
     */
    static int count(List<ItemStack> stacks) {
        return (int) Math.min(Integer.MAX_VALUE, stacks.stream().mapToLong(ItemCounts::count).sum());
    }

    private static long count(ItemStack stack) {
        final var inside = Stream.concat(
            stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream(),
            stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).itemCopies()
        ).mapToLong(ItemCounts::count).sum();

        // Each item in the stack holds the same items. The count is capped at each level, so
        // however deep stacks are nested, multiplying them can't overflow.
        return Math.min(Integer.MAX_VALUE, stack.getCount() * (1 + inside));
    }
}
