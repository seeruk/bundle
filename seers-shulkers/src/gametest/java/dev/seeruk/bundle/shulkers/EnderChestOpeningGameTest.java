package dev.seeruk.bundle.shulkers;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.level.block.Blocks;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.BOX;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.BOX_IN_CHEST;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.ENDER_CHEST;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.LEFT;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.OTHER;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.RIGHT;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.assertDiamonds;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.assertOpen;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.assertPickedUp;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.box;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.click;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.clickInventory;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.diamonds;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.diamondsDropped;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.diamondsIn;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.openEnderChestOf;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.playerWithBoxInEnderChest;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.playerWithOpenBoxInEnderChest;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.position;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.succeedOnceClosed;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.useEnderChest;

public class EnderChestOpeningGameTest {
    @GameTest
    public void opensABoxInTheEnderChest(GameTestHelper helper) {
        final var player = playerWithBoxInEnderChest(helper, diamonds(5));
        useEnderChest(helper, player);

        click(player, BOX_IN_CHEST, RIGHT, ContainerInput.PICKUP);

        assertOpen(helper, player);
        helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 5, "diamonds shown");
        helper.succeed();
    }

    @GameTest
    public void opensABoxInTheInventoryFromTheEnderChestsScreen(GameTestHelper helper) {
        final var player = playerWithBoxInEnderChest(helper);
        player.getInventory().setItem(BOX, box(diamonds(5)));
        useEnderChest(helper, player);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertOpen(helper, player);
        helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 5, "diamonds shown");
        helper.succeed();
    }

    @GameTest
    public void opensABoxWhenTheEnderChestWasOpenedWithoutABlock(GameTestHelper helper) {
        final var player = playerWithBoxInEnderChest(helper, diamonds(5));

        // As another mod's command might
        openEnderChestOf(player, player);
        click(player, BOX_IN_CHEST, RIGHT, ContainerInput.PICKUP);
        assertOpen(helper, player);
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        assertInBox(helper, player, 0);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenABoxInAnotherPlayersEnderChest(GameTestHelper helper) {
        final var owner = playerWithBoxInEnderChest(helper);
        final var player = player(helper);
        openEnderChestOf(owner, player);

        click(player, BOX_IN_CHEST, RIGHT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.succeed();
    }

    @GameTest
    public void doesNotOpenABoxInTheInventoryFromAnotherPlayersEnderChest(GameTestHelper helper) {
        final var player = player(helper);
        player.getInventory().setItem(BOX, box());
        openEnderChestOf(player(helper), player);

        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertPickedUp(helper, player);
        helper.succeed();
    }

    @GameTest
    public void savesChangesToTheBoxInTheEnderChestStraightAway(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper);
        player.getInventory().setItem(OTHER, diamonds(5));

        clickInventory(player, OTHER, LEFT, ContainerInput.QUICK_MOVE);
        assertInBox(helper, player, 5);
        assertDiamonds(helper, player, 5);

        click(player, 0, RIGHT, ContainerInput.PICKUP);
        assertInBox(helper, player, 2);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void swapsWithTheHotbarSlotThatHasTheBoxsNumber(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper);
        player.getInventory().setItem(BOX_IN_CHEST, diamonds(5));

        click(player, 0, BOX_IN_CHEST, ContainerInput.SWAP);

        assertInBox(helper, player, 5);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void switchesToABoxInTheInventory(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));
        player.getInventory().setItem(BOX, box(diamonds(7)));

        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);
        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        assertOpen(helper, player);
        helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 7, "diamonds shown");
        assertInBox(helper, player, 0);
        assertDiamonds(helper, player, 12);
        helper.succeed();
    }

    @GameTest
    public void closesWhenThePlayerLeavesTheEnderChest(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));

        player.setPos(player.position().add(0, 20, 0));
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        assertInBox(helper, player, 5);
        assertDiamonds(helper, player, 5);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void closesWhenTheEnderChestIsBroken(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));

        helper.setBlock(ENDER_CHEST, Blocks.AIR);
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        assertInBox(helper, player, 5);
        assertDiamonds(helper, player, 5);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void keepsABoxInTheInventoryOpenWhenTheEnderChestIsBroken(GameTestHelper helper) {
        final var player = playerWithBoxInEnderChest(helper);
        player.getInventory().setItem(BOX, box(diamonds(5)));
        useEnderChest(helper, player);
        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        helper.setBlock(ENDER_CHEST, Blocks.AIR);

        // Later, as Vanilla closes menus that aren't valid when it ticks the player
        helper.runAfterDelay(2, () -> {
            assertOpen(helper, player);
            click(player, 0, LEFT, ContainerInput.QUICK_MOVE);
            helper.assertValueEqual(diamondsIn(player.getInventory().getItem(BOX)), 0, "diamonds in the box");
            assertDiamonds(helper, player, 5);
            helper.succeed();
        });
    }

    @GameTest
    public void doesNotDuplicateItemsWhenSomeoneElseTakesTheBox(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));
        final var other = player(helper);

        // As another mod might let an admin do
        openEnderChestOf(player, other);
        click(other, BOX_IN_CHEST, LEFT, ContainerInput.QUICK_MOVE);
        click(player, 0, LEFT, ContainerInput.QUICK_MOVE);

        helper.assertValueEqual(diamondsIn(other), 5, "diamonds the other player has");
        assertDiamonds(helper, player, 0);
        succeedOnceClosed(helper, player);
    }

    @GameTest
    public void keepsTheBoxInTheEnderChestWhenThePlayerDies(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));
        click(player, 0, RIGHT, ContainerInput.PICKUP);

        player.hurtServer(helper.getLevel(), player.damageSources().genericKill(), Float.MAX_VALUE);

        // Later, as what's on the cursor would be lost if the box closed before they respawned
        helper.runAfterDelay(2, () -> {
            final var players = helper.getLevel().getServer().getPlayerList();
            final var respawned = players.respawn(player, false, Entity.RemovalReason.KILLED);

            assertInBox(helper, respawned, 2);
            helper.assertValueEqual(diamondsDropped(helper), 3, "diamonds dropped");
            assertDiamonds(helper, respawned, 5);
            helper.succeed();
        });
    }

    @GameTest
    public void losesNothingWhenThePlayerDisconnects(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));
        click(player, 0, RIGHT, ContainerInput.PICKUP);

        player.connection.disconnect(Component.literal("Disconnected"));
        final var rejoined = player(helper, new NameAndId(player.getGameProfile()));

        // Vanilla drops what's on the cursor, whatever's open
        assertInBox(helper, rejoined, 2);
        helper.assertValueEqual(diamondsDropped(helper), 3, "diamonds dropped");
        assertDiamonds(helper, rejoined, 5);
        helper.succeed();
    }

    private static void assertInBox(GameTestHelper helper, ServerPlayer player, int expected) {
        final var box = player.getEnderChestInventory().getItem(BOX_IN_CHEST);
        helper.assertValueEqual(diamondsIn(box), expected, "diamonds in the box");
    }
}
