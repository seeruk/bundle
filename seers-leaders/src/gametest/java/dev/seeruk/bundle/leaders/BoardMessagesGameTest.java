package dev.seeruk.bundle.leaders;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.Mannequin;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static dev.seeruk.bundle.core.testing.StatScores.addObjective;
import static dev.seeruk.bundle.core.testing.StatScores.setScore;
import static dev.seeruk.bundle.core.testing.TestCommands.executeAsAdmin;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;
import static dev.seeruk.bundle.leaders.LeadersFixtures.category;
import static dev.seeruk.bundle.leaders.LeadersFixtures.config;
import static dev.seeruk.bundle.leaders.LeadersFixtures.mannequinsOnBlock;
import static dev.seeruk.bundle.leaders.LeadersFixtures.playerFacingBlock;
import static dev.seeruk.bundle.leaders.LeadersFixtures.withBoardDescription;

public class BoardMessagesGameTest {
    // The test config's boards list the top 2 players, as "<rank>. <description>", and mark the
    // viewer's line with "(you)".

    private static List<String> lines(GameTestHelper helper, LeadersConfig config, Optional<UUID> viewer) {
        final var server = helper.getLevel().getServer();
        final var category = config.categories().getFirst();
        return List.of(BoardMessages.of(server, config.board(), category, viewer).getString().split("\n"));
    }

    private static String name(ServerPlayer player) {
        return player.getGameProfile().name();
    }

    // A leader mannequin for the server config's default `miner` category, as using one runs the
    // server's own handler, with the server's config. Earlier messages are taken, e.g. other tests'
    // players joining.
    private static Mannequin placedMiner(GameTestHelper helper, ServerPlayer player) throws CommandSyntaxException {
        executeAsAdmin(helper, player, "leaders place miner");
        takeSystemMessages(player);
        return mannequinsOnBlock(helper).getFirst();
    }

    private static InteractionResult use(
        GameTestHelper helper,
        ServerPlayer player,
        Mannequin mannequin,
        InteractionHand hand
    ) {
        return UseEntityCallback.EVENT.invoker().interact(player, helper.getLevel(), hand, mannequin, null);
    }

    @GameTest
    public void listsTheTopPlayersInOrder(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "board_top");
        final var config = config("board_top", objective);
        final var first = player(helper);
        final var second = player(helper);
        final var third = player(helper);

        try {
            setScore(second, objective, 2);
            setScore(first, objective, 3);
            setScore(third, objective, 1);
            Leaders.refresh(server, config);

            final var lines = lines(helper, config, Optional.empty());
            helper.assertValueEqual(lines.size(), 3, "lines");
            helper.assertTrue(lines.get(1).contains(name(first)), "First line should be the leader: " + lines);
            helper.assertTrue(lines.get(2).contains(name(second)), "Second line should be second: " + lines);
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void linesUseTheCategorysDescription(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "board_description");
        final var config = config("board_description", objective);
        final var player = player(helper);

        try {
            setScore(player, objective, 3);
            Leaders.refresh(server, config);

            final var lines = lines(helper, config, Optional.empty());
            helper.assertTrue(lines.get(1).contains(name(player) + " - 3"), "Should use the description: " + lines);
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void linesUseTheCategorysBoardDescriptionIfItHasOne(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "board_own_description");
        final var category = category("board_own_description", objective, true);
        final var config = config(withBoardDescription(category, "${player} scored ${value}"));
        final var player = player(helper);

        try {
            setScore(player, objective, 3);
            Leaders.refresh(server, config);

            final var lines = lines(helper, config, Optional.empty());
            helper.assertTrue(
                lines.get(1).contains(name(player) + " scored 3"),
                "Should use the board description: " + lines
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void addsTheViewersOwnLineWhenTheyreRankedLower(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "board_lower");
        final var config = config("board_lower", objective);
        final var viewer = player(helper);

        try {
            setScore(player(helper), objective, 3);
            setScore(player(helper), objective, 2);
            setScore(viewer, objective, 1);
            Leaders.refresh(server, config);

            final var lines = lines(helper, config, Optional.of(viewer.getUUID()));
            helper.assertValueEqual(lines.size(), 4, "lines");
            helper.assertTrue(lines.get(3).startsWith("3."), "Last line should be rank 3: " + lines);
            helper.assertTrue(lines.get(3).contains(name(viewer)), "Last line should be the viewer's: " + lines);
            helper.assertTrue(lines.get(3).contains("(you)"), "Viewer's line should be their own line: " + lines);
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void showsTheViewersOwnLineInTheTopPlayers(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "board_in_top");
        final var config = config("board_in_top", objective);
        final var viewer = player(helper);

        try {
            setScore(player(helper), objective, 3);
            setScore(viewer, objective, 2);
            setScore(player(helper), objective, 1);
            Leaders.refresh(server, config);

            final var lines = lines(helper, config, Optional.of(viewer.getUUID()));
            helper.assertValueEqual(lines.size(), 3, "lines");
            helper.assertTrue(lines.get(2).contains(name(viewer)), "Second line should be the viewer's: " + lines);
            helper.assertTrue(lines.get(2).contains("(you)"), "Viewer's line should be their own line: " + lines);
            helper.assertFalse(lines.get(1).contains("(you)"), "Leader's line shouldn't be the viewer's: " + lines);
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void saysWhenNobodyIsRanked(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "board_empty");
        final var config = config("board_empty", objective);

        try {
            Leaders.refresh(server, config);

            final var lines = lines(helper, config, Optional.empty());
            helper.assertValueEqual(lines.size(), 2, "lines");
            helper.assertValueEqual(lines.get(1), "Nobody ranked", "line after the header");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void usingALeaderMannequinShowsItsBoardOnce(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);

        // A Vanilla client uses it with each hand in turn, so this checks only the main hand
        // shows the board
        final var mainHand = use(helper, player, mannequin, InteractionHand.MAIN_HAND);
        final var offHand = use(helper, player, mannequin, InteractionHand.OFF_HAND);

        helper.assertValueEqual(mainHand, InteractionResult.SUCCESS, "main hand result");
        helper.assertValueEqual(offHand, InteractionResult.SUCCESS, "off hand result");
        final var messages = takeSystemMessages(player);
        helper.assertValueEqual(messages.size(), 1, "messages");
        helper.assertTrue(messages.getFirst().contains("Miner"), "Should show the Miner board: " + messages);
        helper.succeed();
    }

    @GameTest
    public void holdingUseOnALeaderMannequinShowsItsBoardOnce(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);

        use(helper, player, mannequin, InteractionHand.MAIN_HAND);
        use(helper, player, mannequin, InteractionHand.MAIN_HAND);

        helper.assertValueEqual(takeSystemMessages(player).size(), 1, "messages");
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void usingALeaderMannequinAgainShowsItsBoardAgain(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        final var mannequin = placedMiner(helper, player);
        use(helper, player, mannequin, InteractionHand.MAIN_HAND);
        takeSystemMessages(player);

        final var again = LeaderMannequins.HELD_USE_TICKS * 2;
        helper.runAfterDelay(again, () -> use(helper, player, mannequin, InteractionHand.MAIN_HAND));
        // A message sent after the test's first tick only reaches the test player's connection on
        // the tick after. Other tests' players join and leave meanwhile, so only boards count.
        helper.runAfterDelay(again + 1, () -> {
            final var boards = takeSystemMessages(player).stream().filter(message -> message.contains("Miner"));
            helper.assertValueEqual(boards.count(), 1L, "boards");
            helper.succeed();
        });
    }
}
