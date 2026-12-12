package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.shulkers.network.GoBackPayload;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

import static dev.seeruk.bundle.core.testing.TestPlayers.takePackets;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.BOX;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.BOX_IN_CHEST;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.ENDER_CHEST;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.LEFT;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.OTHER;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.RIGHT;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.assertDiamonds;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.assertOpen;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.box;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.click;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.clickInventory;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.diamonds;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.diamondsDropped;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.openEnderChestOf;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.playerWithBoxInEnderChest;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.playerWithOpenBox;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.playerWithOpenBoxInEnderChest;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.send;

public class GoingBackGameTest {
    @GameTest
    public void goesBackToTheInventory(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        takePackets(player, ClientboundContainerClosePacket.class);

        goBack(player);

        // Closing the client's screen would move the mouse
        helper.assertValueEqual(
            takePackets(player, ClientboundContainerClosePacket.class).size(), 0, "screens closed for the client");
        assertInventoryOpen(helper, player);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void goesBackToTheEnderChest(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));
        takePackets(player, ClientboundOpenScreenPacket.class);

        goBack(player);

        final var titles = takePackets(player, ClientboundOpenScreenPacket.class).stream()
            .map(packet -> packet.getTitle().getString())
            .toList();
        helper.assertValueEqual(titles, List.of("Ender Chest"), "titles of screens opened");
        assertEnderChestOpen(helper, player);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void goesBackToTheEnderChestAfterSwitchingToABoxInTheInventory(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper);
        player.getInventory().setItem(BOX, box());
        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);

        goBack(player);

        assertEnderChestOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void goesBackToTheInventoryAfterSwitchingBoxes(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper);
        player.getInventory().setItem(OTHER, box());
        clickInventory(player, OTHER, RIGHT, ContainerInput.PICKUP);

        goBack(player);

        assertInventoryOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void goesBackToTheInventoryIfTheEnderChestWasOpenedWithoutABlock(GameTestHelper helper) {
        final var player = playerWithBoxInEnderChest(helper);
        openEnderChestOf(player, player);
        click(player, BOX_IN_CHEST, RIGHT, ContainerInput.PICKUP);
        assertOpen(helper, player);

        goBack(player);

        assertInventoryOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void opensTheBoxAgainAfterGoingBackToTheEnderChest(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));
        goBack(player);

        click(player, BOX_IN_CHEST, RIGHT, ContainerInput.PICKUP);
        assertOpen(helper, player);
        goBack(player);

        assertEnderChestOpen(helper, player);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void closesTheEnderChestItWentBackToOnceItIsBroken(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper);
        goBack(player);
        assertEnderChestOpen(helper, player);

        helper.setBlock(ENDER_CHEST, Blocks.AIR);

        // Vanilla closes menus that aren't valid when it ticks the player
        helper.succeedWhen(() -> assertInventoryOpen(helper, player));
    }

    @GameTest
    public void closesTheBoxIfTheEnderChestIsBroken(GameTestHelper helper) {
        // The box is in the inventory, as one in the ender chest would close without going back
        final var player = playerWithOpenBoxInEnderChest(helper);
        player.getInventory().setItem(BOX, box(diamonds(5)));
        clickInventory(player, BOX, RIGHT, ContainerInput.PICKUP);
        helper.setBlock(ENDER_CHEST, Blocks.AIR);

        assertClosesWhenGoingBack(helper, player);
        assertDiamonds(helper, player, 5);
        helper.succeed();
    }

    @GameTest
    public void closesTheBoxIfTheEnderChestIsTooFarAway(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper);
        player.setPos(player.position().add(0, 20, 0));

        assertClosesWhenGoingBack(helper, player);
        helper.succeed();
    }

    @GameTest
    public void keepsWhatIsOnTheCursorWhenGoingBackToTheInventory(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        click(player, 0, LEFT, ContainerInput.PICKUP);

        goBack(player);

        assertKeptDiamonds(helper, player);
        helper.succeed();
    }

    @GameTest
    public void keepsWhatIsOnTheCursorWhenGoingBackToTheEnderChest(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper, diamonds(5));
        click(player, 0, LEFT, ContainerInput.PICKUP);

        goBack(player);

        assertKeptDiamonds(helper, player);
        helper.succeed();
    }

    @GameTest
    public void doesNotCountAsOpeningTheEnderChestAgain(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper);

        goBack(player);

        assertEnderChestOpen(helper, player);
        final var opened = player.getStats().getValue(Stats.CUSTOM.get(Stats.OPEN_ENDERCHEST));
        helper.assertValueEqual(opened, 1, "ender chests opened");
        helper.succeed();
    }

    @GameTest
    public void ignoresRequestsToGoBackFromOtherMenus(GameTestHelper helper) {
        final var player = playerWithOpenBoxInEnderChest(helper);
        goBack(player);
        final var enderChest = player.containerMenu;

        goBack(player);

        helper.assertTrue(player.containerMenu == enderChest, "The ender chest should still be open");
        helper.succeed();
    }

    @GameTest
    public void ignoresRequestsToGoBackFromDeadPlayers(GameTestHelper helper) {
        final var player = playerWithOpenBox(helper, diamonds(5));
        click(player, 0, RIGHT, ContainerInput.PICKUP);
        player.hurtServer(helper.getLevel(), player.damageSources().genericKill(), Float.MAX_VALUE);

        goBack(player);

        // The box was dropped when they died, but what's on the cursor stays until they respawn
        assertOpen(helper, player);
        helper.assertTrue(player.containerMenu.getCarried().is(Items.DIAMOND), "Diamonds should be on the cursor");
        helper.assertValueEqual(diamondsDropped(helper), 2, "diamonds dropped");
        helper.succeed();
    }

    private static void goBack(ServerPlayer player) {
        send(player, new GoBackPayload());
    }

    private static void assertInventoryOpen(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(player.containerMenu == player.inventoryMenu, "Only the inventory should be open");
    }

    private static void assertEnderChestOpen(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(
            player.containerMenu instanceof ChestMenu chest
                && chest.getContainer() == player.getEnderChestInventory(),
            "The ender chest should be open"
        );
    }

    private static void assertClosesWhenGoingBack(GameTestHelper helper, ServerPlayer player) {
        takePackets(player, ClientboundContainerClosePacket.class);

        goBack(player);

        assertInventoryOpen(helper, player);
        helper.assertValueEqual(
            takePackets(player, ClientboundContainerClosePacket.class).size(), 1, "screens closed for the client");
    }

    // What's on the cursor goes in the inventory, as when Vanilla closes a screen
    private static void assertKeptDiamonds(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "Nothing should be on the cursor");
        helper.assertValueEqual(player.getInventory().countItem(Items.DIAMOND), 5, "diamonds in the inventory");
        assertDiamonds(helper, player, 5);
    }
}
