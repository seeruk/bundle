package dev.seeruk.bundle.propswap.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.testing.TestCommands;
import dev.seeruk.bundle.propswap.PropSwapMode;
import dev.seeruk.bundle.propswap.SeersPropSwap;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.util.List;

import static dev.seeruk.bundle.core.testing.TestCommands.execute;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;

public class PropSwapCommandGameTest {
    @GameTest
    public void registersNameAndNamespacedName(GameTestHelper helper) {
        final var root = TestCommands.dispatcher(helper.getLevel().getServer()).getRoot();

        helper.assertTrue(
            root.getChild(PropSwapCommand.NAME) != null,
            "Command not registered as " + PropSwapCommand.NAME
        );

        helper.assertTrue(
            root.getChild(SeersPropSwap.MOD_ID + ":" + PropSwapCommand.NAME) != null,
            "Command not registered as " + SeersPropSwap.MOD_ID + ":" + PropSwapCommand.NAME
        );

        helper.succeed();
    }

    @SuppressWarnings("removal")
    @GameTest
    public void togglesPropSwap(GameTestHelper helper) throws CommandSyntaxException {
        final var player = helper.makeMockServerPlayerInLevel();

        helper.assertValueEqual(execute(helper, player, PropSwapCommand.NAME), 1, "enable result");
        helper.assertTrue(PropSwapMode.isEnabled(player), "PropSwap wasn't enabled");

        helper.assertValueEqual(execute(helper, player, PropSwapCommand.NAME), 1, "disable result");
        helper.assertFalse(PropSwapMode.isEnabled(player), "PropSwap wasn't disabled");

        helper.succeed();
    }

    @GameTest
    public void repliesWithTheConfiguredMessages(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        // Run without suppressing what it says, so it can be read
        final var dispatcher = TestCommands.dispatcher(helper.getLevel().getServer());
        dispatcher.execute(PropSwapCommand.NAME, player.createCommandSourceStack());
        dispatcher.execute(PropSwapCommand.NAME, player.createCommandSourceStack());

        helper.assertValueEqual(takeSystemMessages(player), List.of("PropSwap enabled", "PropSwap disabled"), "replies");
        helper.succeed();
    }

    @GameTest
    public void refusesNonPlayers(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var source = server.createCommandSourceStack().withSuppressedOutput();

        try {
            TestCommands.dispatcher(server).execute(PropSwapCommand.NAME, source);
            helper.fail("Command didn't fail for a non-player");
        } catch (CommandSyntaxException e) {
            helper.succeed();
        }
    }
}
