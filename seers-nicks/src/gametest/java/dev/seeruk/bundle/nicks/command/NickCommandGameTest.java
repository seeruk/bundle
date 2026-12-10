package dev.seeruk.bundle.nicks.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.testing.TestCommands;
import dev.seeruk.bundle.nicks.Nickname;
import dev.seeruk.bundle.nicks.Nicknames;
import dev.seeruk.bundle.nicks.SeersNicks;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;

import static dev.seeruk.bundle.core.testing.TestCommands.adminSource;
import static dev.seeruk.bundle.core.testing.TestCommands.execute;
import static dev.seeruk.bundle.core.testing.TestCommands.executeAsAdmin;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;
import static dev.seeruk.bundle.nicks.NicksFixtures.nickname;

public class NickCommandGameTest {
    @GameTest
    public void registersNameAndNamespacedName(GameTestHelper helper) {
        final var root = TestCommands.dispatcher(helper.getLevel().getServer()).getRoot();

        helper.assertTrue(
            root.getChild(NickCommand.NAME) != null,
            "Command not registered as " + NickCommand.NAME
        );

        helper.assertTrue(
            root.getChild(SeersNicks.MOD_ID + ":" + NickCommand.NAME) != null,
            "Command not registered as " + SeersNicks.MOD_ID + ":" + NickCommand.NAME
        );

        helper.succeed();
    }

    @GameTest
    public void setsOwnNickname(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        final var nickname = nickname("Seer is ");

        // We can also cheekily check that spaces are supported here too...
        final var result = execute(helper, player, NickCommand.NAME + " set " + nickname);

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(nicknameFor(player), Optional.of(nickname), "nickname");
        helper.succeed();
    }

    @GameTest
    public void repliesWithTheConfiguredMessages(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var nickname = nickname("Seer");

        // Runs without suppressed output, so the replies can be read
        final var dispatcher = TestCommands.dispatcher(helper.getLevel().getServer());
        for (final var subcommand : List.of(" set " + nickname, " reset", " reset")) {
            dispatcher.execute(NickCommand.NAME + subcommand, player.createCommandSourceStack());
        }

        helper.assertValueEqual(
            takeSystemMessages(player),
            List.of(
                "Your nickname is now: " + Nickname.PREFIX + nickname,
                "Your nickname has been reset",
                "You don't have a nickname"
            ),
            "replies"
        );
        helper.succeed();
    }

    @GameTest
    public void adminsAreToldAboutTheOtherPlayer(GameTestHelper helper) throws CommandSyntaxException {
        final var admin = player(helper);
        final var target = player(helper);
        final var name = target.getGameProfile().name();
        final var nickname = nickname("Seer");
        // Takes Vanilla's message about the target joining, so it's left out
        takeSystemMessages(admin);

        // Runs without suppressed output, so the replies can be read
        final var dispatcher = TestCommands.dispatcher(helper.getLevel().getServer());
        for (final var subcommand : List.of(
            " set " + nickname,
            " set " + "a".repeat(Nickname.MAX_LENGTH + 1),
            " reset",
            " reset"
        )) {
            dispatcher.execute(NickCommand.NAME + " player " + name + subcommand, adminSource(admin));
        }

        helper.assertValueEqual(
            takeSystemMessages(admin),
            List.of(
                name + "'s nickname is now: " + Nickname.PREFIX + nickname,
                "Nicknames can't be longer than " + Nickname.MAX_LENGTH + " characters (yours is "
                    + (Nickname.MAX_LENGTH + 1) + ")",
                name + "'s nickname has been reset",
                name + " doesn't have a nickname"
            ),
            "replies"
        );
        helper.succeed();
    }

    @GameTest
    public void resetsOwnNickname(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        execute(helper, player, NickCommand.NAME + " set " + nickname("Seer"));

        final var result = execute(helper, player, NickCommand.NAME + " reset");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(nicknameFor(player), Optional.empty(), "nickname");
        helper.succeed();
    }

    @GameTest
    public void subcommandNamesCanBeNicknames(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var nickname = nickname("reset ");

        execute(helper, player, NickCommand.NAME + " set " + nickname);

        helper.assertValueEqual(nicknameFor(player), Optional.of(nickname), "nickname");
        helper.succeed();
    }

    @GameTest
    public void failedEditReturnsZero(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        final var result = execute(helper, player, NickCommand.NAME + " set " + "a".repeat(Nickname.MAX_LENGTH + 1));

        helper.assertValueEqual(result, 0, "command result");
        helper.assertValueEqual(nicknameFor(player), Optional.empty(), "nickname");
        helper.succeed();
    }

    @GameTest
    public void adminsCanSetOtherPlayersNicknames(GameTestHelper helper) throws CommandSyntaxException {
        final var admin = player(helper);
        final var target = player(helper);

        final var nickname = nickname("Seer");

        final var result = executeAsAdmin(
            helper,
            admin,
            NickCommand.NAME + " player " + target.getGameProfile().name() + " set <b>" + nickname + "</b>"
        );

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(nicknameFor(target), Optional.of(nickname), "nickname");
        helper.succeed();
    }

    @GameTest
    public void adminsCanResetOtherPlayersNicknames(GameTestHelper helper) throws CommandSyntaxException {
        final var admin = player(helper);
        final var target = player(helper);
        execute(helper, target, NickCommand.NAME + " set " + nickname("Seer"));

        final var result = executeAsAdmin(
            helper,
            admin,
            NickCommand.NAME + " player " + target.getGameProfile().name() + " reset"
        );

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(nicknameFor(target), Optional.empty(), "nickname");
        helper.succeed();
    }

    @GameTest
    public void onlyAdminsCanUsePlayerSubcommand(GameTestHelper helper) {
        final var player = player(helper);
        final var subcommand = TestCommands.dispatcher(helper.getLevel().getServer()).getRoot()
            .getChild(NickCommand.NAME)
            .getChild("player");

        helper.assertFalse(subcommand.canUse(player.createCommandSourceStack()), "Player could use it");
        helper.assertTrue(subcommand.canUse(adminSource(player)), "Admin couldn't use it");
        helper.succeed();
    }

    @GameTest
    public void refusesNonPlayers(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var source = server.createCommandSourceStack().withSuppressedOutput();

        try {
            TestCommands.dispatcher(server).execute(NickCommand.NAME + " set Seer", source);
            helper.fail("Command didn't fail for a non-player");
        } catch (CommandSyntaxException e) {
            helper.succeed();
        }
    }

    private static Optional<String> nicknameFor(ServerPlayer player) {
        return Nicknames.get(player.getUUID()).map(Component::getString);
    }
}
