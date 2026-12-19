package dev.seeruk.bundle.leaders;

import dev.seeruk.bundle.core.names.PlayerSelection;
import dev.seeruk.bundle.core.time.Schedule;
import dev.seeruk.bundle.leaders.Leaderboard.Standing;
import dev.seeruk.bundle.leaders.LeadersConfig.Period;
import dev.seeruk.bundle.leaders.LeadersFixtures.PeriodEnded;
import dev.seeruk.bundle.leaders.LeadersFixtures.Won;
import dev.seeruk.bundle.text.TextTemplate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static dev.seeruk.bundle.core.testing.StatScores.addObjective;
import static dev.seeruk.bundle.core.testing.StatScores.setScore;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;
import static dev.seeruk.bundle.core.testing.TestTimes.DAILY;
import static dev.seeruk.bundle.core.testing.TestTimes.at;
import static dev.seeruk.bundle.core.testing.TestTimes.uniqueDay;
import static dev.seeruk.bundle.leaders.LeadersFixtures.ALSO_ENDS;
import static dev.seeruk.bundle.leaders.LeadersFixtures.FAILING_PERIOD;
import static dev.seeruk.bundle.leaders.LeadersFixtures.eventsFor;
import static dev.seeruk.bundle.leaders.LeadersFixtures.excluding;
import static dev.seeruk.bundle.leaders.LeadersFixtures.periodConfig;
import static dev.seeruk.bundle.leaders.LeadersFixtures.periodEventsFor;
import static dev.seeruk.bundle.leaders.LeadersFixtures.periodsConfig;
import static dev.seeruk.bundle.leaders.LeadersFixtures.standingsAsFailingPeriodEnded;

public class PeriodsGameTest {
    // Periods end every day at 18:00 (see TestTimes.DAILY), and each check is given a clock fixed
    // at a time (see TestTimes.at), so these don't depend on the real clock. Each test starts on
    // its own day. The rules for when periods start and end are tested in core's
    // StatPeriodsGameTest, so these cover what Leaders adds on top.

    @GameTest
    public void periodOnlyCountsWhatHappensAfterItStarts(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_counts");
        final var config = periodConfig("counts", objective, DAILY);
        final var player = player(helper);

        try {
            // The first check starts the period, snapshotting the 5 the player already has
            setScore(player, objective, 5);
            Periods.endIfDue(server, config, at(day));

            // So only the 3 gained since counts
            setScore(player, objective, 8);
            Leaders.refresh(server, config);

            helper.assertValueEqual(
                Leaders.standing(new Seat("counts", 1)),
                Optional.of(new Standing(player.getUUID(), 3)),
                "standing"
            );
            helper.assertValueEqual(periodEventsFor("counts"), List.of(), "events");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void periodKeepsWhatWasCountedBeforeAnObjectiveIsReset(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_reset");
        final var config = periodConfig("reset", objective, DAILY);
        final var player = player(helper);

        try {
            setScore(player, objective, 5);
            Periods.endIfDue(server, config, at(day));
            setScore(player, objective, 8);

            // Made again, so the player's score starts from 0, then they gain 2 more
            final var remade = addObjective(server, "periods_reset");
            setScore(player, remade, 2);
            Leaders.refresh(server, config);

            helper.assertValueEqual(
                Leaders.standing(new Seat("reset", 1)),
                Optional.of(new Standing(player.getUUID(), 5)),
                "standing"
            );
        } finally {
            server.getScoreboard().removeObjective(server.getScoreboard().getObjective("periods_reset"));
        }

        helper.succeed();
    }

    @GameTest
    public void periodKeepsWhatWasCountedBeforeAScoreIsSetLower(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_lowered");
        final var config = periodConfig("lowered", objective, DAILY);
        final var player = player(helper);

        try {
            setScore(player, objective, 5);
            Periods.endIfDue(server, config, at(day));
            setScore(player, objective, 8);

            // Set lower, then they gain 2 more
            setScore(player, objective, 1);
            setScore(player, objective, 3);
            Leaders.refresh(server, config);

            helper.assertValueEqual(
                Leaders.standing(new Seat("lowered", 1)),
                Optional.of(new Standing(player.getUUID(), 5)),
                "standing"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void periodLeavesOutExcludedPlayersWhoseStatsWereReset(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_excluded");
        final var excluded = player(helper);
        final var included = player(helper);
        final var config = excluding(
            periodConfig("excluded", objective, DAILY),
            PlayerSelection.of(List.of(excluded.getUUID().toString()))
        );

        try {
            Periods.endIfDue(server, config, at(day));
            // What's counted before a reset is kept apart from players' stats
            setScore(excluded, objective, 8);
            setScore(excluded, objective, 1);
            setScore(included, objective, 2);

            Periods.endIfDue(server, config, at(day.plusDays(1)));

            helper.assertValueEqual(
                periodEventsFor("excluded").getFirst().winners().stream().map(Won::player).toList(),
                List.of(included.getUUID()),
                "winners"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void endingPeriodFiresEventOnceSavesResultsAndStartsAgain(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_ends");
        final var config = periodConfig("ends", objective, DAILY);
        final var player = player(helper);

        try {
            Periods.endIfDue(server, config, at(day));
            setScore(player, objective, 4);

            // The next day's 18:00 has passed, so the period ends. Checking again does nothing, as
            // the new period started at that 18:00.
            Periods.endIfDue(server, config, at(day.plusDays(1)));
            Periods.endIfDue(server, config, at(day.plusDays(1)));

            // The 4 is saved as last period's result, and the new period counts from 4, so nobody
            // has scored in it yet

            // Here, we're expecting to get the event for the period that initially ended when we
            // checked the day after the period started.
            helper.assertValueEqual(
                periodEventsFor("ends"),
                List.of(new PeriodEnded("ends", List.of(new Won("ends", player.getUUID(), 4, "4")), true)),
                "events"
            );

            // And then we check the previous and current standings
            helper.assertValueEqual(
                Leaders.previous(server, new Seat("ends", 1)),
                Optional.of(new Standing(player.getUUID(), 4)),
                "previous"
            );
            helper.assertValueEqual(Leaders.standing(new Seat("ends", 1)), Optional.empty(), "standing once ended");

            // The new period counts what's gained after it started
            setScore(player, objective, 6);
            Leaders.refresh(server, config);
            helper.assertValueEqual(
                Leaders.standing(new Seat("ends", 1)),
                Optional.of(new Standing(player.getUUID(), 2)),
                "standing in the new period"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void failingListenersDoNotSkipOtherEventsOrLeaveOldBoards(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_fails");
        final var config = periodsConfig(List.of(FAILING_PERIOD, ALSO_ENDS), objective, DAILY);
        final var player = player(helper);

        try {
            Periods.endIfDue(server, config, at(day));
            setScore(player, objective, 4);

            helper.assertTrue(Periods.endIfDue(server, config, at(day.plusDays(1))), "The periods didn't end");
            helper.assertFalse(Periods.endIfDue(server, config, at(day.plusDays(1))), "The periods ended again");

            helper.assertValueEqual(
                periodEventsFor(FAILING_PERIOD),
                List.of(new PeriodEnded(
                    FAILING_PERIOD,
                    List.of(new Won(FAILING_PERIOD, player.getUUID(), 4, "4")),
                    true
                )),
                "events"
            );
            helper.assertValueEqual(
                periodEventsFor(ALSO_ENDS),
                List.of(new PeriodEnded(ALSO_ENDS, List.of(new Won(ALSO_ENDS, player.getUUID(), 4, "4")), true)),
                "other period's events"
            );
            // Taking the lead as the period ended, then losing it as the next started
            helper.assertValueEqual(eventsFor(FAILING_PERIOD).size(), 2, "leader changes");
            // The boards are already the next periods' when the end is fired
            helper.assertValueEqual(standingsAsFailingPeriodEnded(), List.of(Optional.empty()), "other period's leader");
            helper.assertTrue(
                takeSystemMessages(player).stream().anyMatch(message -> message.startsWith(FAILING_PERIOD + " ended")),
                "The winners weren't announced"
            );
            helper.assertValueEqual(
                Leaders.previous(server, new Seat(FAILING_PERIOD, 1)),
                Optional.of(new Standing(player.getUUID(), 4)),
                "previous"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void periodNobodyScoredInHasNoWinners(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_nobody");
        final var config = periodConfig("nobody", objective, DAILY);
        final var player = player(helper);

        try {
            // The first period has a winner
            Periods.endIfDue(server, config, at(day));
            setScore(player, objective, 4);
            Periods.endIfDue(server, config, at(day.plusDays(1)));

            // The second doesn't, as the score didn't change after it started
            Periods.endIfDue(server, config, at(day.plusDays(2)));

            helper.assertValueEqual(
                periodEventsFor("nobody").getLast(),
                new PeriodEnded("nobody", List.of(), false),
                "last event"
            );
            helper.assertValueEqual(Leaders.previous(server, new Seat("nobody", 1)), Optional.empty(), "previous");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void endingPeriodIsAnnounced(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_announced");
        final var config = periodConfig("announced", objective, DAILY);
        final var player = player(helper);

        try {
            Periods.endIfDue(server, config, at(day));
            setScore(player, objective, 4);

            Periods.endIfDue(server, config, at(day.plusDays(1)));

            // Announcements go to everyone, including other tests' players, so only this test's
            // period is looked for
            helper.assertValueEqual(
                takeSystemMessages(player).stream().filter(message -> message.startsWith("announced ended")).toList(),
                List.of("announced ended\nTest: " + player.getGameProfile().name()),
                "announcements"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void periodEndingAfterWholePeriodsWereMissedIsNotAnnounced(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_missed");
        final var config = periodConfig("missed", objective, DAILY);
        final var player = player(helper);

        try {
            Periods.endIfDue(server, config, at(day));
            setScore(player, objective, 4);

            // Two 18:00s have passed, so the next day's period was missed entirely. The period
            // still ends, but its winners could be from long ago, so they aren't announced.
            Periods.endIfDue(server, config, at(day.plusDays(2)));

            helper.assertValueEqual(
                periodEventsFor("missed"),
                List.of(new PeriodEnded("missed", List.of(new Won("missed", player.getUUID(), 4, "4")), false)),
                "events"
            );
            helper.assertValueEqual(
                takeSystemMessages(player).stream().filter(message -> message.startsWith("missed ended")).toList(),
                List.of(),
                "announcements"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void changedScheduleStartsAgainQuietly(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_changed");
        final var player = player(helper);

        try {
            Periods.endIfDue(server, periodConfig("changed", objective, DAILY), at(day));
            setScore(player, objective, 4);

            // 20:00 has passed under the new schedule, but the old period never ran on it, so it
            // starts again from now, rather than ending with winners
            final var changed = periodConfig("changed", objective, Schedule.daily(LocalTime.of(20, 0)));
            Periods.endIfDue(server, changed, at(day.plusHours(2)));

            // Had it not started again, the old snapshot would still count the 4
            Leaders.refresh(server, changed);

            helper.assertValueEqual(periodEventsFor("changed"), List.of(), "events");
            helper.assertValueEqual(Leaders.standing(new Seat("changed", 1)), Optional.empty(), "standing");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void periodsNoCategoryUsesArentKeptTrackOf(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_unused");
        final var used = periodConfig("used", objective, DAILY);
        final var periods = new ArrayList<>(used.periods());
        periods.add(new Period("unused", TextTemplate.parse("unused"), DAILY));
        final var config = new LeadersConfig(
            used.refreshSeconds(),
            used.timezone(),
            used.excludedPlayers(),
            used.announcement(),
            used.periodAnnouncement(),
            used.board(),
            periods,
            used.categories()
        );

        try {
            Periods.endIfDue(server, config, at(day));
            Periods.endIfDue(server, config, at(day.plusDays(1)));

            helper.assertValueEqual(periodEventsFor("used").size(), 1, "used period's events");
            helper.assertValueEqual(periodEventsFor("unused"), List.of(), "unused period's events");
            helper.assertValueEqual(Periods.atStart(server, "unused"), Optional.empty(), "unused period's start");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void endIfDueSaysWhetherItRankedEveryCategory(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var objective = addObjective(server, "periods_ranked");
        final var config = periodConfig("ranked", objective, DAILY);

        try {
            helper.assertTrue(Periods.endIfDue(server, config, at(day)), "Didn't rank when the period started");
            helper.assertFalse(Periods.endIfDue(server, config, at(day.plusHours(1))), "Ranked while it was running");
            helper.assertTrue(Periods.endIfDue(server, config, at(day.plusDays(1))), "Didn't rank when it ended");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }
}
