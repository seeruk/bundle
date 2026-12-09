package dev.seeruk.bundle.core.api;

import dev.seeruk.bundle.core.api.StatEvents.StatReset;
import dev.seeruk.bundle.core.testing.EventLog;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.scores.ScoreHolder;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static dev.seeruk.bundle.core.testing.StatScores.addObjective;
import static dev.seeruk.bundle.core.testing.StatScores.setScore;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class StatEventsGameTest implements ModInitializer {
    // The scoreboard is shared by every test on the server, so each test uses its own objectives

    private static final EventLog<Map<UUID, Map<String, StatReset>>> RESETTING = new EventLog<>();
    private static final Predicate<String> SCORES = name -> name.startsWith("scoreboard:");

    @Override
    public void onInitialize() {
        StatEvents.STATS_RESETTING.register((server, resets) -> RESETTING.record(resets));
    }

    @GameTest
    public void removingAnObjectiveFiresWithPlayersScores(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_removed");
        final var player = player(helper);
        setScore(player, objective, 7);

        server.getScoreboard().removeObjective(objective);

        helper.assertValueEqual(
            resetsOf(player.getUUID(), SCORES),
            List.of(Map.of("scoreboard:stat_events_removed", new StatReset(7, 0))),
            "stats resetting"
        );
        helper.succeed();
    }

    @GameTest
    public void removingAnObjectiveFiresWithOfflinePlayersScores(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_removed_offline");
        final var player = player(helper);
        setScore(player, objective, 4);
        player.connection.disconnect(Component.literal("Left the game"));

        server.getScoreboard().removeObjective(objective);

        helper.assertValueEqual(
            resetsOf(player.getUUID(), SCORES),
            List.of(Map.of("scoreboard:stat_events_removed_offline", new StatReset(4, 0))),
            "stats resetting"
        );
        helper.succeed();
    }

    @GameTest
    public void removingAnObjectiveDoesntFireForScoresThatArentPlayers(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_removed_not_players");
        final var holder = ScoreHolder.forNameOnly("#stat_events_removed_not_players");
        final var mob = helper.spawn(EntityTypes.PIG, 1, 1, 1);
        server.getScoreboard().getOrCreatePlayerScore(holder, objective).set(5);
        server.getScoreboard().getOrCreatePlayerScore(mob, objective).set(5);
        final var mark = RESETTING.mark();

        server.getScoreboard().removeObjective(objective);

        helper.assertValueEqual(
            RESETTING.matchingSince(mark, resets -> resets.values().stream()
                .anyMatch(values -> values.containsKey("scoreboard:stat_events_removed_not_players"))),
            List.of(),
            "stats resetting"
        );
        helper.succeed();
    }

    @GameTest
    public void resettingAPlayersScoreFiresWithOnlyThatScore(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var reset = addObjective(server, "stat_events_reset");
        final var kept = addObjective(server, "stat_events_kept");
        final var player = player(helper);
        setScore(player, reset, 3);
        setScore(player, kept, 4);

        try {
            server.getScoreboard().resetSinglePlayerScore(player, reset);

            helper.assertValueEqual(
                resetsOf(player.getUUID(), SCORES),
                List.of(Map.of("scoreboard:stat_events_reset", new StatReset(3, 0))),
                "stats resetting"
            );
        } finally {
            server.getScoreboard().removeObjective(reset);
            server.getScoreboard().removeObjective(kept);
        }
        helper.succeed();
    }

    @GameTest
    public void resettingScoresThatArentPlayersDoesntFire(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_not_players");
        final var holder = ScoreHolder.forNameOnly("#stat_events_not_players");
        server.getScoreboard().getOrCreatePlayerScore(holder, objective).set(5);
        final var mark = RESETTING.mark();

        try {
            server.getScoreboard().resetAllPlayerScores(holder);

            helper.assertValueEqual(
                RESETTING.matchingSince(mark, resets -> resets.values().stream()
                    .anyMatch(values -> values.containsKey("scoreboard:stat_events_not_players"))),
                List.of(),
                "stats resetting"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }
        helper.succeed();
    }

    @GameTest
    public void resettingAnOfflinePlayersScoreFires(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_offline");
        final var player = player(helper);
        setScore(player, objective, 6);
        player.connection.disconnect(Component.literal("Left the game"));

        try {
            server.getScoreboard().resetAllPlayerScores(ScoreHolder.forNameOnly(player.getScoreboardName()));

            helper.assertValueEqual(
                resetsOf(player.getUUID(), SCORES),
                List.of(Map.of("scoreboard:stat_events_offline", new StatReset(6, 0))),
                "stats resetting"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }
        helper.succeed();
    }

    @GameTest
    public void settingAPlayersScoreLowerFires(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_lowered");
        final var player = player(helper);
        setScore(player, objective, 5);

        try {
            setScore(player, objective, 2);

            helper.assertValueEqual(
                resetsOf(player.getUUID(), SCORES),
                List.of(Map.of("scoreboard:stat_events_lowered", new StatReset(5, 2))),
                "stats resetting"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }
        helper.succeed();
    }

    @GameTest
    public void settingAPlayersScoreHigherOrTheSameDoesntFire(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_raised");
        final var player = player(helper);
        setScore(player, objective, 5);

        try {
            setScore(player, objective, 5);
            setScore(player, objective, 9);

            helper.assertValueEqual(resetsOf(player.getUUID(), SCORES), List.of(), "stats resetting");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }
        helper.succeed();
    }

    @GameTest
    public void settingScoresThatArentPlayersLowerDoesntFire(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_events_others_lowered");
        final var holder = ScoreHolder.forNameOnly("#stat_events_others_lowered");
        final var mob = helper.spawn(EntityTypes.PIG, 1, 1, 1);
        server.getScoreboard().getOrCreatePlayerScore(holder, objective).set(5);
        server.getScoreboard().getOrCreatePlayerScore(mob, objective).set(5);
        final var mark = RESETTING.mark();

        try {
            server.getScoreboard().getOrCreatePlayerScore(holder, objective).set(2);
            server.getScoreboard().getOrCreatePlayerScore(mob, objective).set(2);

            helper.assertValueEqual(
                RESETTING.matchingSince(mark, resets -> resets.values().stream()
                    .anyMatch(values -> values.containsKey("scoreboard:stat_events_others_lowered"))),
                List.of(),
                "stats resetting"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }
        helper.succeed();
    }

    @GameTest
    public void settingAPlayersVanillaStatLowerFires(GameTestHelper helper) {
        final var player = player(helper);
        final var stat = Stats.CUSTOM.get(Stats.TIME_SINCE_REST);
        player.getStats().setValue(player, stat, 40);

        player.resetStat(stat);

        helper.assertValueEqual(
            resetsOf(player.getUUID(), stat.getName()::equals),
            List.of(Map.of(stat.getName(), new StatReset(40, 0))),
            "stats resetting"
        );
        helper.succeed();
    }

    // The resets of the player's given stats that each event so far gave, leaving out other stats,
    // and events with none of them, so stats the test didn't change can't fail it
    private static List<Map<String, StatReset>> resetsOf(UUID player, Predicate<String> stats) {
        return RESETTING.matching(resets -> resets.containsKey(player)).stream()
            .map(resets -> resets.get(player).entrySet().stream()
                .filter(entry -> stats.test(entry.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)))
            .filter(resets -> !resets.isEmpty())
            .toList();
    }
}
