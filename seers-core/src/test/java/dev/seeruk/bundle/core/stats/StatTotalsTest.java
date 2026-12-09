package dev.seeruk.bundle.core.stats;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class StatTotalsTest {
    private static final UUID SEER = new UUID(0, 1);
    private static final UUID ALEX = new UUID(0, 2);

    private static final Map<String, StatSelection> SELECTIONS = Map.of(
        "miner", StatSelection.of(List.of("minecraft.mined:*", "!minecraft.mined:minecraft.dirt")),
        "stone", StatSelection.of(List.of("minecraft.mined:minecraft.stone")),
        "jumper", StatSelection.of(List.of("minecraft.custom:minecraft.jump"))
    );

    @Nested
    class Sum {
        private static final Map<String, Integer> VALUES = Map.of(
            "minecraft.mined:minecraft.stone", 10,
            "minecraft.mined:minecraft.dirt", 5,
            "minecraft.killed:minecraft.zombie", 3
        );

        // Seer's total for a selection of the patterns, out of the values
        private static long total(List<String> patterns, Map<String, Integer> values) {
            return StatTotals.of(Map.of("only", StatSelection.of(patterns))).sum(Map.of(SEER, values)).get("only").get(SEER);
        }

        static Stream<Arguments> shouldSum() {
            return Stream.of(
                Arguments.of("Adds up every selected stat", List.of("minecraft.mined:*"), 15L),
                Arguments.of(
                    "Counts a stat once when patterns overlap",
                    List.of("minecraft.mined:*", "minecraft.mined:minecraft.stone"),
                    15L
                ),
                Arguments.of(
                    "Leaves out excluded stats",
                    List.of("minecraft.mined:*", "!minecraft.mined:minecraft.dirt"),
                    10L
                ),
                Arguments.of(
                    "Adds stats of different types",
                    List.of("minecraft.mined:minecraft.dirt", "minecraft.killed:*"),
                    8L
                ),
                Arguments.of("Is zero when nothing matches", List.of("scoreboard:missing"), 0L)
            );
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource
        void shouldSum(final String description, final List<String> patterns, final long expected) {
            assertEquals(expected, total(patterns, VALUES));
        }

        @Test
        void addsBeyondIntegerLimits() {
            final var values = Map.of("a", Integer.MAX_VALUE, "b", Integer.MAX_VALUE);
            assertEquals(2L * Integer.MAX_VALUE, total(List.of("*"), values));
        }

        @Test
        void addsUpEachSelectionForEachPlayer() {
            final var stats = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 5, "minecraft.mined:minecraft.dirt", 7),
                ALEX, Map.of("minecraft.mined:minecraft.iron_ore", 2, "minecraft.custom:minecraft.jump", 9)
            );

            // Stone is in both "miner" and "stone", and dirt is left out of "miner"
            assertEquals(
                Map.of(
                    "miner", Map.of(SEER, 5L, ALEX, 2L),
                    "stone", Map.of(SEER, 5L, ALEX, 0L),
                    "jumper", Map.of(SEER, 0L, ALEX, 9L)
                ),
                StatTotals.of(SELECTIONS).sum(stats)
            );
        }

        @Test
        void addsValuesBelowZero() {
            final var values = Map.of("minecraft.mined:minecraft.stone", 5, "minecraft.mined:minecraft.sand", -2);
            assertEquals(3L, total(List.of("minecraft.mined:*"), values));
        }

        @Test
        void givesTheSameTotalsWhenKeptBetweenCalls() {
            final var totals = StatTotals.of(SELECTIONS);
            totals.sum(Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 5)));

            // Stone was seen in the last call, and jump wasn't
            final var stats = Map.of(
                ALEX, Map.of("minecraft.mined:minecraft.stone", 2, "minecraft.custom:minecraft.jump", 4)
            );
            assertEquals(StatTotals.of(SELECTIONS).sum(stats), totals.sum(stats));
        }

        @Test
        void hasEverySelectionWithoutAnyPlayers() {
            assertEquals(
                Map.of("miner", Map.of(), "stone", Map.of(), "jumper", Map.of()),
                StatTotals.of(SELECTIONS).sum(Map.of())
            );
        }
    }

    @Nested
    class SumSince {
        @Test
        void addsUpOnlyWhatWentUp() {
            final var before = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 5, "minecraft.custom:minecraft.jump", 9)
            );
            final var now = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 8, "minecraft.custom:minecraft.jump", 9),
                ALEX, Map.of("minecraft.mined:minecraft.stone", 2)
            );

            // Seer's stone went up by 3, and Alex had nothing before, so counts from 0
            assertEquals(
                Map.of(
                    "miner", Map.of(SEER, 3L, ALEX, 2L),
                    "stone", Map.of(SEER, 3L, ALEX, 2L),
                    "jumper", Map.of(SEER, 0L, ALEX, 0L)
                ),
                StatTotals.of(SELECTIONS).sumSince(now, before, Map.of())
            );
        }

        @Test
        void countsStatsThatWentDownUnseenFromZero() {
            final var before = Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 5, "minecraft.mined:minecraft.sand", 1));
            final var now = Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 2, "minecraft.mined:minecraft.sand", 4));

            // Stone went down without a recorded reset, so it counts from 0, and has its 2, as well
            // as sand's 3
            assertEquals(5L, StatTotals.of(SELECTIONS).sumSince(now, before, Map.of()).get("miner").get(SEER));
        }

        @Test
        void countsWhatResetStatsCountedBefore() {
            final var before = Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 5));
            final var now = Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 2));
            final var resets = Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 10L));

            assertEquals(12L, StatTotals.of(SELECTIONS).sumSince(now, before, resets).get("miner").get(SEER));
        }

        @Test
        void countsResetStatsMissingNow() {
            // Seer's stone was removed after counting 10, and Alex only has a reset
            final var before = Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 5));
            final var now = Map.of(SEER, Map.<String, Integer>of());
            final var resets = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 10L),
                ALEX, Map.of("minecraft.mined:minecraft.stone", 4L)
            );

            final var totals = StatTotals.of(SELECTIONS).sumSince(now, before, resets).get("miner");
            assertEquals(10L, totals.get(SEER));
            assertEquals(4L, totals.get(ALEX));
        }

        @Test
        void sumsChangesAcrossTheFullScoreboardRange() {
            final var before = Map.of(SEER, Map.of("scoreboard:x", Integer.MIN_VALUE, "scoreboard:y", Integer.MAX_VALUE));
            final var now = Map.of(SEER, Map.of("scoreboard:x", Integer.MAX_VALUE, "scoreboard:y", Integer.MIN_VALUE));
            final var totals = StatTotals.of(Map.of("scores", StatSelection.of(List.of("scoreboard:*"))));
            final var expected = Map.of("scores", Map.of(SEER, 4_294_967_295L));

            assertEquals(expected, totals.sumSince(now, before, Map.of()));
            assertEquals(expected, totals.sum(StatChanges.since(now, before, Map.of())));
        }

        @Test
        void matchesSummingTheChanges() {
            // Steve only has stats from before, so has no totals now
            final var steve = new UUID(0, 3);
            final var before = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 5, "minecraft.mined:minecraft.dirt", 2),
                steve, Map.of("minecraft.mined:minecraft.stone", 1)
            );
            final var now = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 9, "minecraft.mined:minecraft.dirt", 1),
                ALEX, Map.of("minecraft.custom:minecraft.jump", 4)
            );
            final var totals = StatTotals.of(SELECTIONS);

            assertEquals(totals.sum(StatChanges.since(now, before, Map.of())), totals.sumSince(now, before, Map.of()));
        }

        @Test
        void matchesSummingTheChangesWithResets() {
            // Steve has no stats now, only a reset
            final var steve = new UUID(0, 3);
            final var before = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 5, "minecraft.mined:minecraft.dirt", 2),
                steve, Map.of("minecraft.mined:minecraft.stone", 1)
            );
            final var now = Map.of(SEER, Map.of("minecraft.mined:minecraft.stone", 3));
            final var resets = Map.of(
                SEER, Map.of("minecraft.mined:minecraft.stone", 6L, "minecraft.mined:minecraft.dirt", 1L),
                steve, Map.of("minecraft.mined:minecraft.stone", 2L)
            );
            final var totals = StatTotals.of(SELECTIONS);

            assertEquals(totals.sum(StatChanges.since(now, before, resets)), totals.sumSince(now, before, resets));
        }
    }
}
