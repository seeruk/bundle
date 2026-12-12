package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.shulkers.network.OpenBoxPayload;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.GameType;

import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.BOX;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.OTHER;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.assertNotOpen;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.assertOpen;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.box;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.diamonds;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.playerWithBox;
import static dev.seeruk.bundle.shulkers.ShulkerBoxFixtures.send;

public class CreativeOpeningGameTest {
    @GameTest
    public void opensABoxInTheCreativeInventory(GameTestHelper helper) {
        final var player = creativePlayerWithBox(helper);

        send(player, new OpenBoxPayload(BOX));

        assertOpen(helper, player);
        helper.assertValueEqual(player.containerMenu.getSlot(0).getItem().getCount(), 5, "diamonds shown");
        helper.succeed();
    }

    @GameTest
    public void opensABoxInTheOffHand(GameTestHelper helper) {
        final var player = creativePlayerWithBox(helper);
        player.getInventory().setItem(Inventory.SLOT_OFFHAND, box());

        send(player, new OpenBoxPayload(Inventory.SLOT_OFFHAND));

        assertOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void ignoresSlotsWithoutABox(GameTestHelper helper) {
        final var player = creativePlayerWithBox(helper);
        player.getInventory().setItem(OTHER, diamonds(1));

        for (final var slot : new int[] {OTHER, OTHER + 1, -1, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            send(player, new OpenBoxPayload(slot));
            assertNotOpen(helper, player);
        }
        helper.succeed();
    }

    @GameTest
    public void ignoresBoxesThatCannotBeOpened(GameTestHelper helper) {
        final var player = creativePlayerWithBox(helper);
        player.getInventory().getItem(BOX).set(DataComponents.MAX_STACK_SIZE, 2);
        player.getInventory().getItem(BOX).setCount(2);

        assertDoesNotOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void ignoresRequestsWithSomethingOnTheCursor(GameTestHelper helper) {
        final var player = creativePlayerWithBox(helper);
        player.containerMenu.setCarried(diamonds(1));

        assertDoesNotOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void ignoresRequestsWhileAnotherScreenIsOpen(GameTestHelper helper) {
        final var player = creativePlayerWithBox(helper);
        player.openMenu(new SimpleMenuProvider(
            (id, inventory, opener) -> ChestMenu.threeRows(id, inventory, new SimpleContainer(27)),
            Component.literal("Chest")
        ));

        assertDoesNotOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void ignoresRequestsFromSpectators(GameTestHelper helper) {
        final var player = playerWithBox(helper, diamonds(5));
        player.setGameMode(GameType.SPECTATOR);

        assertDoesNotOpen(helper, player);
        helper.succeed();
    }

    @GameTest
    public void ignoresRequestsFromDeadPlayers(GameTestHelper helper) {
        final var player = playerWithBox(helper, diamonds(5));
        player.setHealth(0);

        assertDoesNotOpen(helper, player);
        helper.succeed();
    }

    private static ServerPlayer creativePlayerWithBox(GameTestHelper helper) {
        final var player = playerWithBox(helper, diamonds(5));
        player.setGameMode(GameType.CREATIVE);
        return player;
    }

    private static void assertDoesNotOpen(GameTestHelper helper, ServerPlayer player) {
        final var menu = player.containerMenu;

        send(player, new OpenBoxPayload(BOX));

        helper.assertTrue(player.containerMenu == menu, "The player's screen shouldn't change");
    }
}
