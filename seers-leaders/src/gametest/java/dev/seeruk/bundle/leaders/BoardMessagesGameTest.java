package dev.seeruk.bundle.leaders;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static dev.seeruk.bundle.core.testing.StatScores.addObjective;
import static dev.seeruk.bundle.core.testing.StatScores.setScore;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.leaders.LeadersFixtures.category;
import static dev.seeruk.bundle.leaders.LeadersFixtures.config;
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
}
