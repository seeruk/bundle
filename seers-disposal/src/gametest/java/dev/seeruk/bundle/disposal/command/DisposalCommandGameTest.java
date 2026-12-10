package dev.seeruk.bundle.disposal.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.testing.TestCommands;
import dev.seeruk.bundle.disposal.DisposalMenu;
import dev.seeruk.bundle.disposal.SeersDisposal;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

import java.util.List;

import static dev.seeruk.bundle.core.testing.TestCommands.execute;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;

public class DisposalCommandGameTest {
    @GameTest
    public void registersNameAndNamespacedName(GameTestHelper helper) {
        final var root = TestCommands.dispatcher(helper.getLevel().getServer()).getRoot();

        helper.assertTrue(
            root.getChild(DisposalCommand.NAME) != null,
            "Command not registered as " + DisposalCommand.NAME
        );

        helper.assertTrue(
            root.getChild(SeersDisposal.MOD_ID + ":" + DisposalCommand.NAME) != null,
            "Command not registered as " + SeersDisposal.MOD_ID + ":" + DisposalCommand.NAME
        );

        helper.succeed();
    }

    @SuppressWarnings("removal")
    @GameTest
    public void opensDisposalMenu(GameTestHelper helper) throws CommandSyntaxException {
        final var player = helper.makeMockServerPlayerInLevel();

        final var result = execute(helper, player, DisposalCommand.NAME);

        helper.assertValueEqual(result, 1, "command result");
        helper.assertTrue(player.containerMenu instanceof DisposalMenu, "Menu wasn't opened");

        player.closeContainer();
        helper.succeed();
    }

    @GameTest
    public void refusesSpectators(GameTestHelper helper) throws CommandSyntaxException {
        final var player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SPECTATOR);

        final var result = execute(helper, player, DisposalCommand.NAME);

        helper.assertValueEqual(result, 0, "command result");
        // player.containerMenu can't be null, and is set to their inventory when one isn't open
        helper.assertTrue(player.containerMenu == player.inventoryMenu, "A menu was opened for a spectator");

        helper.succeed();
    }

    @GameTest
    public void tellsSpectatorsTheyCantUseIt(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        player.setGameMode(GameType.SPECTATOR);

        // Run without suppressing what it says, so it can be read
        TestCommands.dispatcher(helper.getLevel().getServer()).execute(
            DisposalCommand.NAME,
            player.createCommandSourceStack()
        );

        helper.assertValueEqual(takeSystemMessages(player), List.of("You can't use Disposal while spectating"), "replies");
        helper.succeed();
    }

    @GameTest
    public void failsForNonPlayer(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var source = server.createCommandSourceStack().withSuppressedOutput();

        try {
            TestCommands.dispatcher(server).execute(DisposalCommand.NAME, source);
            helper.fail("Command didn't fail for a non-player");
        } catch (CommandSyntaxException e) {
            helper.succeed();
        }
    }
}
