package dev.seeruk.bundle.disposal;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.List;

public class ItemCountsGameTest {
    @GameTest
    public void deeplyNestedStacksCountAtMostTheMostAnIntCanHold(GameTestHelper helper) {
        // Stacks of 99 boxes, each holding the stack before, 9 deep, which is past what a long can
        // hold if it isn't capped
        var stack = boxes();
        for (var depth = 0; depth < 9; depth++) {
            final var holding = boxes();
            holding.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(stack)));
            stack = holding;
        }

        helper.assertValueEqual(ItemCounts.count(List.of(stack)), Integer.MAX_VALUE, "count");
        helper.succeed();
    }

    // A stack of 99 shulker boxes, which admins can make by raising their `max_stack_size`
    private static ItemStack boxes() {
        final var boxes = new ItemStack(Items.SHULKER_BOX);
        boxes.set(DataComponents.MAX_STACK_SIZE, 99);
        boxes.setCount(99);
        return boxes;
    }
}
