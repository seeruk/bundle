package dev.seeruk.bundle.shulkers;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * Shared boxes, clicks, and checks for GameTests about opening shulker boxes.
 */
final class ShulkerBoxFixtures {
    // Slots in the player's inventory. The box is selected, so it's in their main hand.
    static final int BOX = 0;
    static final int OTHER = 1;

    static final int LEFT = AbstractContainerMenu.CONTAINER_CLICK_PRIMARY;
    static final int RIGHT = AbstractContainerMenu.CONTAINER_CLICK_SECONDARY;

    private ShulkerBoxFixtures() {}

    // Where players are, in the test's own space, so items dropped by other tests aren't counted
    static Vec3 position(GameTestHelper helper) {
        return Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 1, 1)));
    }

    static ItemStack box(ItemStack... items) {
        final var box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(Arrays.asList(items)));
        return box;
    }

    static ItemStack diamonds(int count) {
        return new ItemStack(Items.DIAMOND, count);
    }

    // Clicks a slot of the player's inventory, in whichever menu they have open
    static void clickInventory(ServerPlayer player, int inventorySlot, int button, ContainerInput input) {
        click(player, player.containerMenu.findSlot(player.getInventory(), inventorySlot).orElseThrow(), button, input);
    }

    static void click(ServerPlayer player, int slot, int button, ContainerInput input) {
        send(player, slot, button, input, Int2ObjectMaps.emptyMap(), HashedStack.EMPTY);
    }

    static void send(
        ServerPlayer player,
        int slot,
        int button,
        ContainerInput input,
        Int2ObjectMap<HashedStack> changed,
        HashedStack carried
    ) {
        final var menu = player.containerMenu;
        player.connection.handleContainerClick(new ServerboundContainerClickPacket(
            menu.containerId, menu.getStateId(), (short) slot, (byte) button, input, changed, carried
        ));
    }

    static void assertOpen(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(player.containerMenu instanceof OpenedBoxMenu, "A box should be open");
    }

    static void assertNotOpen(GameTestHelper helper, ServerPlayer player) {
        helper.assertFalse(player.containerMenu instanceof OpenedBoxMenu, "A box shouldn't be open");
    }

    // Checks that Vanilla handled a click on a box
    static void assertPickedUp(GameTestHelper helper, ServerPlayer player) {
        assertNotOpen(helper, player);
        helper.assertTrue(player.containerMenu.getCarried().is(Items.SHULKER_BOX), "The box should be picked up");
    }

    // Vanilla closes menus that aren't valid when it ticks the player
    static void succeedOnceClosed(GameTestHelper helper, ServerPlayer player) {
        helper.succeedWhen(() -> assertNotOpen(helper, player));
    }

    // Checks how many diamonds there are anywhere, so none have been duplicated or lost
    static void assertDiamonds(GameTestHelper helper, ServerPlayer player, int expected) {
        final var carried = diamondsIn(player.containerMenu.getCarried());
        final var total = diamondsIn(player) + carried + diamondsDropped(helper);
        helper.assertValueEqual(total, expected, "diamonds in total");
    }

    // Counts what's in their inventory and ender chest
    static int diamondsIn(ServerPlayer player) {
        return diamondsIn(player.getInventory()) + diamondsIn(player.getEnderChestInventory());
    }

    private static int diamondsIn(Container container) {
        return Stream.iterate(0, slot -> slot < container.getContainerSize(), slot -> slot + 1)
            .mapToInt(slot -> diamondsIn(container.getItem(slot)))
            .sum();
    }

    static int diamondsDropped(GameTestHelper helper) {
        final var nearby = AABB.ofSize(position(helper), 4, 4, 4);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, nearby).stream()
            .mapToInt(entity -> diamondsIn(entity.getItem()))
            .sum();
    }

    // Counts what's inside boxes too
    static int diamondsIn(ItemStack stack) {
        if (stack.is(Items.DIAMOND)) {
            return stack.getCount();
        }
        return stack.getCount() * contents(stack).nonEmptyItemCopyStream()
            .mapToInt(ShulkerBoxFixtures::diamondsIn)
            .sum();
    }

    static ItemContainerContents contents(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }
}
