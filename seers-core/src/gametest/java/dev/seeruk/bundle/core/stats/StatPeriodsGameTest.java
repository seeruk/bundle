package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.api.StatEvents.StatReset;
import dev.seeruk.bundle.core.stats.StatPeriods.Ended;
import dev.seeruk.bundle.core.stats.StatPeriods.Outcome;
import dev.seeruk.bundle.core.time.Schedule;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static dev.seeruk.bundle.core.testing.StatScores.addObjective;
import static dev.seeruk.bundle.core.testing.StatScores.setScore;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestTimes.DAILY;
import static dev.seeruk.bundle.core.testing.TestTimes.at;
import static dev.seeruk.bundle.core.testing.TestTimes.uniqueDay;

public class StatPeriodsGameTest {
    // Periods end every day at 18:00 (see TestTimes.DAILY), and each check is given a clock fixed
    // at a time (see TestTimes.at), so these don't depend on the real clock. Each test uses its own
    // period and day.

    private static final StatPeriods PERIODS = StatPeriods.of("stat-periods-test");

    // The given day's 18:00, when our test period ends
    private static Instant sixPm(ZonedDateTime day) {
        return day.withHour(18).toInstant();
    }

    // Every player's stats as they are now, read whenever a period starts or ends
    private static Supplier<Map<UUID, Map<String, Integer>>> stats(MinecraftServer server) {
        return () -> AllPlayerStats.read(server);
    }

    @GameTest
    public void firstCheckStartsQuietly(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var endings = new ArrayList<Ended>();

        final var outcome = PERIODS.endIfDue(server, "first", DAILY, at(uniqueDay()), stats(server), endings::add);

        helper.assertValueEqual(outcome, Outcome.STARTED, "outcome");
        helper.assertValueEqual(endings, List.of(), "endings");
        helper.succeed();
    }

    @GameTest
    public void sinceStartOnlyCountsWhatHappensAfterTheStart(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_periods_since");
        final var player = player(helper);

        try {
            // The first check starts the period, snapshotting the 5 the player already has
            setScore(player, objective, 5);
            PERIODS.endIfDue(server, "since", DAILY, at(uniqueDay()), stats(server), ended -> {});

            // So only the 3 gained since counts
            setScore(player, objective, 8);
            final var since = PERIODS.sinceStart(server, "since", AllPlayerStats.read(server));

            helper.assertValueEqual(
                Optional.ofNullable(since.getOrDefault(
                    player.getUUID(),
                    Map.of()
                ).get("scoreboard:stat_periods_since")),
                Optional.of(3L),
                "since start"
            );
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void sinceStartAddsWhatAScoreCountsAfterItsResetToWhatItCountedBefore(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_periods_reset");
        final var player = player(helper);
        final var stat = "scoreboard:stat_periods_reset";

        try {
            setScore(player, objective, 5);
            PERIODS.endIfDue(server, "reset", DAILY, at(uniqueDay()), stats(server), ended -> {});

            // 3 counted, then reset
            setScore(player, objective, 8);
            PERIODS.recordResets(server, Map.of(player.getUUID(), Map.of(stat, new StatReset(8, 0))), name -> true);
            server.getScoreboard().resetSinglePlayerScore(player, objective);
            helper.assertValueEqual(sinceStart(server, "reset", player, stat), Optional.of(3L), "since start, reset");

            // Then 2 more counted from 0
            setScore(player, objective, 2);
            helper.assertValueEqual(sinceStart(server, "reset", player, stat), Optional.of(5L), "since start");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }

        helper.succeed();
    }

    @GameTest
    public void resetsOfStatsNotCountedArentKept(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        PERIODS.endIfDue(server, "uncounted", DAILY, at(uniqueDay()), stats(server), ended -> {});

        PERIODS.recordResets(
            server,
            Map.of(player.getUUID(), Map.of("scoreboard:stat_periods_uncounted", new StatReset(8, 0))),
            name -> false
        );

        helper.assertValueEqual(PERIODS.resets(server, "uncounted"), Map.of(), "resets");
        helper.succeed();
    }

    @GameTest
    public void sinceStartIsEmptyBeforeAPeriodStarts(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();

        helper.assertValueEqual(
            PERIODS.sinceStart(server, "never_started", AllPlayerStats.read(server)),
            Map.of(),
            "since start"
        );
        helper.succeed();
    }

    @GameTest
    public void periodEndsOnceAtItsSchedule(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var endings = new ArrayList<Ended>();
        PERIODS.endIfDue(server, "ends", DAILY, at(day), stats(server), endings::add);

        // The next day's 18:00 has passed, so it ends. Checking again does nothing, as the next
        // period started at that 18:00.
        final var first = PERIODS.endIfDue(server, "ends", DAILY, at(day.plusDays(1)), stats(server), endings::add);
        final var second = PERIODS.endIfDue(server, "ends", DAILY, at(day.plusDays(1)), stats(server), endings::add);

        helper.assertValueEqual(List.of(first, second), List.of(Outcome.ENDED, Outcome.UNCHANGED), "outcomes");
        // The first period started when it was first checked, not at the 18:00 before that
        helper.assertValueEqual(endings, List.of(new Ended(day.toInstant(), sixPm(day.plusDays(1)), false)), "endings");
        helper.succeed();
    }

    @GameTest
    public void periodDoesNotEndBeforeItsSchedule(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        PERIODS.endIfDue(server, "early", DAILY, at(day), stats(server), ended -> {});

        // Still before the next day's 18:00
        final var outcome = PERIODS.endIfDue(server, "early", DAILY, at(day.plusHours(4)), stats(server), ended -> {});

        helper.assertValueEqual(outcome, Outcome.UNCHANGED, "outcome");
        helper.succeed();
    }

    @GameTest
    public void periodEndsOnceAfterSeveralSchedulesPass(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var endings = new ArrayList<Ended>();
        PERIODS.endIfDue(server, "several", DAILY, at(day), stats(server), endings::add);

        // Two 18:00s have passed, e.g. while the server was stopped, but it only ends once, and
        // says a whole period was missed
        PERIODS.endIfDue(server, "several", DAILY, at(day.plusDays(2)), stats(server), endings::add);

        helper.assertValueEqual(endings, List.of(new Ended(day.toInstant(), sixPm(day.plusDays(2)), true)), "endings");
        helper.succeed();
    }

    @GameTest
    public void clockGoingBackBeforeTheStartStartsAgain(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var endings = new ArrayList<Ended>();
        PERIODS.endIfDue(server, "back", DAILY, at(day), stats(server), endings::add);

        // The period started after this, so its start can't be trusted
        final var outcome = PERIODS.endIfDue(server, "back", DAILY, at(day.minusDays(1)), stats(server), endings::add);

        helper.assertValueEqual(outcome, Outcome.STARTED, "outcome");
        helper.assertValueEqual(endings, List.of(), "endings");
        helper.succeed();
    }

    @GameTest
    public void periodStillEndsAfterTheClockJumpsForwardAndBack(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();

        // The clock jumps 5 years ahead, ending the period, and starting one in 5 years. When the
        // clock comes back, that one starts again from now, so it can still end at the next 18:00.
        final var outcomes = List.of(
            PERIODS.endIfDue(server, "jump", DAILY, at(day), stats(server), ended -> {}),
            PERIODS.endIfDue(server, "jump", DAILY, at(day.plusYears(5)), stats(server), ended -> {}),
            PERIODS.endIfDue(server, "jump", DAILY, at(day.plusHours(1)), stats(server), ended -> {}),
            PERIODS.endIfDue(server, "jump", DAILY, at(day.plusDays(1)), stats(server), ended -> {})
        );

        helper.assertValueEqual(
            outcomes,
            List.of(Outcome.STARTED, Outcome.ENDED, Outcome.STARTED, Outcome.ENDED),
            "outcomes"
        );
        helper.succeed();
    }

    @GameTest
    public void changedScheduleStartsAgain(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var endings = new ArrayList<Ended>();
        PERIODS.endIfDue(server, "changed", DAILY, at(day), stats(server), endings::add);

        // 20:00 has passed under the new schedule, but the period never ran on it, so it starts
        // again, rather than ending
        final var changed = Schedule.daily(LocalTime.of(20, 0));
        final var outcome = PERIODS.endIfDue(server, "changed", changed, at(day.plusHours(2)), stats(server), endings::add);

        helper.assertValueEqual(outcome, Outcome.STARTED, "outcome");
        helper.assertValueEqual(endings, List.of(), "endings");
        helper.succeed();
    }

    @GameTest
    public void changedTimeZoneStartsAgainWithoutEndingThePeriod(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay().withHour(16);
        final var endings = new ArrayList<Ended>();
        PERIODS.endIfDue(server, "changed-zone", DAILY, at(day), stats(server), endings::add);

        final var now = at(day.plusHours(1).plusMinutes(30)).withZone(ZoneOffset.ofHours(1));
        final var outcome = PERIODS.endIfDue(server, "changed-zone", DAILY, now, stats(server), endings::add);

        helper.assertValueEqual(outcome, Outcome.STARTED, "outcome");
        helper.assertValueEqual(endings, List.of(), "endings");
        helper.assertValueEqual(PERIODS.started(server, "changed-zone"), Optional.of(now.instant()), "start");
        helper.succeed();
    }

    @GameTest
    public void equivalentTimeZonesKeepThePeriod(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var utc = at(day).withZone(ZoneId.of("UTC"));
        final var alias = at(day.plusHours(1)).withZone(ZoneId.of("Etc/UTC"));
        final var player = new UUID(0, 1);
        final var baseline = Map.of(player, Map.of("scoreboard:points", 5));
        final var current = Map.of(player, Map.of("scoreboard:points", 8));
        final var endings = new ArrayList<Ended>();
        PERIODS.endIfDue(server, "equivalent-zones", DAILY, utc, () -> baseline, endings::add);

        final var outcome = PERIODS.endIfDue(server, "equivalent-zones", DAILY, alias, () -> current, endings::add);

        helper.assertValueEqual(outcome, Outcome.UNCHANGED, "outcome");
        helper.assertValueEqual(endings, List.of(), "endings");
        helper.assertValueEqual(PERIODS.started(server, "equivalent-zones"), Optional.of(utc.instant()), "start");
        helper.assertValueEqual(PERIODS.atStart(server, "equivalent-zones"), Optional.of(baseline), "baseline");
        helper.succeed();
    }

    @GameTest
    public void endNowEndsThePeriodAndTheNextEndsOnSchedule(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var endings = new ArrayList<Ended>();
        PERIODS.endIfDue(server, "end_now", DAILY, at(day), stats(server), endings::add);

        // Ends at 20:00, before the schedule says, so the next period starts then, and ends at
        // the next day's 18:00 as normal
        final var ended = PERIODS.endNow(server, "end_now", DAILY, at(day.plusHours(1)), stats(server), endings::add);
        final var early = PERIODS.endIfDue(server, "end_now", DAILY, at(day.plusHours(2)), stats(server), endings::add);
        final var onTime = PERIODS.endIfDue(server, "end_now", DAILY, at(day.plusDays(1)), stats(server), endings::add);

        helper.assertValueEqual(
            List.of(ended, early, onTime),
            List.of(Outcome.ENDED, Outcome.UNCHANGED, Outcome.ENDED),
            "outcomes"
        );
        helper.assertValueEqual(
            endings,
            List.of(
                new Ended(day.toInstant(), day.plusHours(1).toInstant(), false),
                new Ended(day.plusHours(1).toInstant(), sixPm(day.plusDays(1)), false)
            ),
            "endings"
        );
        helper.succeed();
    }

    @GameTest
    public void sameSecondRolloverUsesTheStatsAtTheBoundary(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var objective = addObjective(server, "stat_periods_same_second");
        final var stat = "scoreboard:stat_periods_same_second";
        final var player = player(helper);
        final var clock = at(uniqueDay());

        try {
            setScore(player, objective, 2);
            PERIODS.endNow(server, "same_second", DAILY, clock, stats(server), ended -> {});
            PERIODS.endNow(server, "still_running", DAILY, clock, stats(server), ended -> {});
            helper.assertTrue(
                StatSnapshots.held(server, "stat-periods-test:same_second").orElseThrow()
                    == StatSnapshots.held(server, "stat-periods-test:still_running").orElseThrow(),
                "Periods with the same starting stats should share a snapshot"
            );
            setScore(player, objective, 5);

            PERIODS.endNow(server, "same_second", DAILY, clock, stats(server), ended -> {
                final var before = PERIODS.sinceStart(server, "same_second", AllPlayerStats.read(server));
                helper.assertValueEqual(before.get(player.getUUID()).get(stat), 3L, "old period points");
                setScore(player, objective, 6);
            });

            final var current = AllPlayerStats.read(server);
            final var rolledOver = PERIODS.sinceStart(server, "same_second", current);
            final var stillRunning = PERIODS.sinceStart(server, "still_running", current);
            helper.assertValueEqual(rolledOver.get(player.getUUID()).get(stat), 1L, "new period points");
            helper.assertValueEqual(stillRunning.get(player.getUUID()).get(stat), 4L, "other period points");
        } finally {
            server.getScoreboard().removeObjective(objective);
        }
        helper.succeed();
    }

    @GameTest
    public void endNowStartsAPeriodThatHasntStarted(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var endings = new ArrayList<Ended>();

        final var outcome = PERIODS.endNow(server, "end_now_first", DAILY, at(uniqueDay()), stats(server), endings::add);

        helper.assertValueEqual(outcome, Outcome.STARTED, "outcome");
        helper.assertValueEqual(endings, List.of(), "endings");
        helper.succeed();
    }

    @GameTest
    public void playersAtStartAreThoseWithStatsWhenItStarted(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var before = player(helper);
        PERIODS.endIfDue(server, "at_start", DAILY, at(uniqueDay()), stats(server), ended -> {});
        final var after = player(helper);

        final var atStart = PERIODS.playersAtStart(server, "at_start");

        helper.assertTrue(atStart.contains(before.getUUID()), "Player from before the start should be included");
        helper.assertFalse(atStart.contains(after.getUUID()), "Player from after the start shouldn't be included");
        helper.succeed();
    }

    @GameTest
    public void forgetExceptForgetsOnlyTheModsOtherPeriods(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        // A mod of its own, so other tests' periods aren't forgotten
        final var periods = StatPeriods.of("stat-periods-forget-test");
        final var other = StatPeriods.of("stat-periods-forget-other-test");
        final var day = uniqueDay();
        periods.endIfDue(server, "kept", DAILY, at(day), stats(server), ended -> {});
        periods.endIfDue(server, "removed", DAILY, at(day), stats(server), ended -> {});
        other.endIfDue(server, "removed", DAILY, at(day), stats(server), ended -> {});

        final var forgotten = periods.forgetExcept(server, List.of("kept"));

        helper.assertValueEqual(forgotten, List.of("removed"), "forgotten");
        // A forgotten period starts again, but the other mod's period of the same name doesn't
        helper.assertValueEqual(
            periods.endIfDue(server, "removed", DAILY, at(day), stats(server), ended -> {}),
            Outcome.STARTED,
            "removed"
        );
        helper.assertValueEqual(
            periods.endIfDue(server, "kept", DAILY, at(day), stats(server), ended -> {}),
            Outcome.UNCHANGED,
            "kept"
        );
        helper.assertValueEqual(
            other.endIfDue(server, "removed", DAILY, at(day), stats(server), ended -> {}),
            Outcome.UNCHANGED,
            "other mod's"
        );
        helper.succeed();
    }

    @GameTest
    public void asksForStatsOnlyOnceWhenAPeriodEnds(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var day = uniqueDay();
        final var asked = new AtomicInteger();
        final Supplier<Map<UUID, Map<String, Integer>>> counted = () -> {
            asked.incrementAndGet();
            return AllPlayerStats.read(server);
        };

        PERIODS.endIfDue(server, "asks", DAILY, at(day), stats(server), ended -> {});
        PERIODS.endIfDue(server, "asks", DAILY, at(day.plusHours(1)), counted, ended -> {});
        helper.assertValueEqual(asked.get(), 0, "times asked while it's running");

        PERIODS.endIfDue(server, "asks", DAILY, at(day.plusDays(1)), counted, ended -> {});
        helper.assertValueEqual(asked.get(), 1, "times asked when it ended");
        helper.succeed();
    }

    @GameTest
    public void atStartIsTheStatsItStartedFrom(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final Map<UUID, Map<String, Integer>> stats = Map.of(new UUID(0, 1), Map.of("minecraft.custom:minecraft.jump", 3));
        helper.assertValueEqual(PERIODS.atStart(server, "starts_from"), Optional.empty(), "before it started");

        PERIODS.endIfDue(server, "starts_from", DAILY, at(uniqueDay()), () -> stats, ended -> {});

        helper.assertValueEqual(PERIODS.atStart(server, "starts_from"), Optional.of(stats), "once it started");
        helper.succeed();
    }

    // What the player's stat has counted since the period started
    private static Optional<Long> sinceStart(MinecraftServer server, String id, ServerPlayer player, String stat) {
        final var since = PERIODS.sinceStart(server, id, AllPlayerStats.read(server));
        return Optional.ofNullable(since.getOrDefault(player.getUUID(), Map.of()).get(stat));
    }
}
