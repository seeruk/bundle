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

    @Nested
    class Sum {
        private static final Map<String, StatSelection> SELECTIONS = Map.of(
            "miner", StatSelection.of(List.of("minecraft.mined:*", "!minecraft.mined:minecraft.dirt")),
            "stone", StatSelection.of(List.of("minecraft.mined:minecraft.stone")),
            "jumper", StatSelection.of(List.of("minecraft.custom:minecraft.jump"))
        );

        private static final Map<String, Integer> VALUES = Map.of(
            "minecraft.mined:minecraft.stone", 10,
            "minecraft.mined:minecraft.dirt", 5,
            "minecraft.killed:minecraft.zombie", 3
        );

        // Seer's total for a selection of the patterns, out of the values
        private static long total(List<String> patterns, Map<String, Integer> values) {
            return StatTotals.sum(Map.of("only", StatSelection.of(patterns)), Map.of(SEER, values)).get("only").get(SEER);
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
                StatTotals.sum(SELECTIONS, stats)
            );
        }

        @Test
        void hasEverySelectionWithoutAnyPlayers() {
            assertEquals(
                Map.of("miner", Map.of(), "stone", Map.of(), "jumper", Map.of()),
                StatTotals.sum(SELECTIONS, Map.of())
            );
        }
    }
}
