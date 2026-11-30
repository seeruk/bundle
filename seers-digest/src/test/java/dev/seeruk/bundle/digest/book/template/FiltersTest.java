package dev.seeruk.bundle.digest.book.template;

import dev.seeruk.bundle.core.stats.StatUnit;
import dev.seeruk.bundle.digest.DigestConfig.Comparison;
import dev.seeruk.bundle.digest.book.template.Value.Amount;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class FiltersTest {
    private static final List<Comparison> COMPARISONS = List.of(
        new Comparison("pool_length", StatUnit.DISTANCE, 50),
        new Comparison("minecraft_day", StatUnit.DURATION, 1_200),
        new Comparison("pool_volume", StatUnit.COUNT, 2_500)
    );

    // An hour is 72,000 ticks, and a block is 100 centimetres
    private static final Variables VARIABLES = new Variables(
        Map.ofEntries(
            Map.entry("one", Amount.count(1)),
            Map.entry("three", Amount.count(3)),
            Map.entry("big", Amount.count(1_234_567)),
            Map.entry("zero", Amount.count(0)),
            Map.entry("distance", Amount.of(250_000, StatUnit.DISTANCE)),
            Map.entry("hour", Amount.of(72_000, StatUnit.DURATION)),
            Map.entry("long", Amount.of(72_000 * 30, StatUnit.DURATION)),
            Map.entry("longer", Amount.of(72_000 * 30 + 36_000, StatUnit.DURATION)),
            Map.entry("almost", Amount.of(72_000 + 2_000, StatUnit.DURATION)),
            Map.entry("moment", Amount.of(2_000, StatUnit.DURATION)),
            Map.entry("name", Value.Text.of("Seer")),
            Map.entry("grew", Amount.count(112).withPrevious(100)),
            Map.entry("shrank", Amount.count(90).withPrevious(100)),
            Map.entry("same", Amount.count(100).withPrevious(100)),
            Map.entry("from_zero", Amount.count(5).withPrevious(0)),
            Map.entry("travelled", Amount.of(250_000, StatUnit.DISTANCE).withPrevious(200_000))
        ), new Filters(COMPARISONS)
    );

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    static Stream<Arguments> shouldFill() {
        return Stream.of(
            Arguments.of("Shows counts as they are", "big", Optional.of("1,234,567")),
            Arguments.of("Shows distances in blocks", "distance", Optional.of("2,500")),
            Arguments.of("Shows whole hours without decimals", "long", Optional.of("30")),
            Arguments.of("Shows times in hours to 1 place when it has one", "longer", Optional.of("30.5")),
            Arguments.of("Leaves zeroes off the end of decimals", "long|days|round:3", Optional.of("1.25")),
            Arguments.of("Shows text as it is", "name", Optional.of("Seer")),
            Arguments.of("Pluralizes numbers other than 1", "three|plural:player", Optional.of("3 players")),
            Arguments.of("Doesn't pluralize 1", "one|plural:player", Optional.of("1 player")),
            Arguments.of("Pluralizes 0", "zero|plural:player", Optional.of("0 players")),
            Arguments.of("Pluralizes irregular words", "three|plural:person:people", Optional.of("3 people")),
            Arguments.of("Pluralizes by the number as it's shown", "almost|plural:hour", Optional.of("1 hour")),
            Arguments.of("Agrees with 1", "one|agree:was:were", Optional.of("was")),
            Arguments.of("Agrees with numbers other than 1", "three|agree:was:were", Optional.of("were")),
            Arguments.of("Agrees by the number as it's shown", "almost|agree:is:are", Optional.of("is")),
            Arguments.of("Shows nothing for agreement without both words", "three|agree:was", Optional.empty()),
            Arguments.of(
                "Keeps numbers at least the bound",
                "three|at_least:3|plural:player",
                Optional.of("3 players")
            ),
            Arguments.of(
                "Shows nothing for numbers below the bound",
                "zero|at_least:1|plural:player",
                Optional.empty()
            ),
            Arguments.of("Keeps numbers at most the bound", "one|at_most:1", Optional.of("1")),
            Arguments.of("Shows nothing for numbers above the bound", "three|at_most:1", Optional.empty()),
            Arguments.of("Bounds by the number as it's shown", "almost|at_most:1", Optional.of("1")),
            Arguments.of("Shows nothing for bounds that aren't numbers", "three|at_least:many", Optional.empty()),
            Arguments.of("Shows distances in kilometres", "distance|km", Optional.of("2.5")),
            Arguments.of("Shows times in seconds", "hour|seconds", Optional.of("3,600")),
            Arguments.of("Shows times in minutes", "hour|minutes", Optional.of("60")),
            Arguments.of("Shows times in days", "long|days", Optional.of("1.3")),
            Arguments.of("Rounds to the given places", "long|days|round:2", Optional.of("1.25")),
            Arguments.of("Applies filters in order", "hour|minutes|plural:minute", Optional.of("60 minutes")),
            Arguments.of("Shows nothing for numbers shown as 0", "moment", Optional.empty()),
            Arguments.of("Shows nothing for plurals of numbers shown as 0", "moment|plural:hour", Optional.empty()),
            Arguments.of("Shows real zeroes", "zero", Optional.of("0")),
            Arguments.of("Shows nothing for units that don't fit", "distance|hours", Optional.empty()),
            Arguments.of("Shows nothing for filters on text", "name|plural:name", Optional.empty()),
            Arguments.of("Shows nothing for unknown filters", "three|loudly", Optional.empty()),
            Arguments.of("Shows nothing for plurals without a word", "three|plural", Optional.empty()),
            Arguments.of("Shows nothing for unknown values", "nobody", Optional.empty()),
            Arguments.of("Compares with a comparison", "distance|per:pool_length", Optional.of("50")),
            Arguments.of("Compares to 2 places", "big|per:pool_volume", Optional.of("493.83")),
            Arguments.of("Compares durations in seconds", "long|per:minecraft_day", Optional.of("90")),
            Arguments.of(
                "Compares whatever unit the number is shown in",
                "distance|km|per:pool_length",
                Optional.of("50")
            ),
            Arguments.of("Shows nothing for comparisons of other units", "hour|per:pool_length", Optional.empty()),
            Arguments.of("Shows ratios as percentages", "three|per:pool_volume|percent|round:2", Optional.of("0.12%")),
            Arguments.of("Shows nothing for percentages shown as 0", "three|per:pool_volume|percent", Optional.empty()),
            Arguments.of("Shows how much a number went up", "grew|change", Optional.of("12")),
            Arguments.of("Shows how much a number went down, without a sign", "shrank|change", Optional.of("10")),
            Arguments.of("Shows changes in the number's unit", "travelled|change|km", Optional.of("0.5")),
            Arguments.of("Shows a change as a percentage", "grew|change|percent", Optional.of("12%")),
            Arguments.of("Shows a number as a percentage of the last issue's", "shrank|percent", Optional.of("90%")),
            Arguments.of("Shows nothing for percentages of 0", "from_zero|change|percent", Optional.empty()),
            Arguments.of("Shows nothing for changes without a last issue", "three|change", Optional.empty()),
            Arguments.of("Says a number went up", "grew|direction:up:down", Optional.of("up")),
            Arguments.of("Says a number went down", "shrank|direction:up:down", Optional.of("down")),
            Arguments.of("Says a number stayed the same", "same|direction:up:down:level", Optional.of("level")),
            Arguments.of(
                "Shows nothing for the same number without a word for it",
                "same|direction:up:down",
                Optional.empty()
            ),
            Arguments.of(
                "Shows nothing for directions without a last issue",
                "three|direction:up:down",
                Optional.empty()
            )
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void shouldFill(final String description, final String placeholder, final Optional<String> expected) {
        assertEquals(expected, VARIABLES.fill(placeholder).map(Component::getString));
    }

    static Stream<Arguments> shouldFindProblems() {
        return Stream.of(
            Arguments.of("Finds unknown values", "nobody", Optional.of("there's nothing called nobody")),
            Arguments.of("Finds unknown filters", "three|loudly", Optional.of("there's no filter called loudly")),
            Arguments.of("Finds filters on text", "name|plural:name", Optional.of("plural needs a number, not text")),
            Arguments.of(
                "Finds units that don't fit",
                "distance|hours",
                Optional.of("hours needs a duration, not a distance")
            ),
            Arguments.of("Finds missing words", "three|plural", Optional.of("plural needs a word, e.g. plural:player")),
            Arguments.of(
                "Finds unknown comparisons",
                "distance|per:sun",
                Optional.of("there's no comparison called sun")
            ),
            Arguments.of(
                "Finds comparisons of other units",
                "hour|per:pool_length",
                Optional.of("per:pool_length needs a distance, not a duration")
            ),
            Arguments.of(
                "Finds changes of ratios",
                "distance|per:pool_length|change",
                Optional.of("change needs a stat, not a ratio")
            ),
            Arguments.of("Passes over filters that don't read well", "zero|at_least:1|plural:player", Optional.empty()),
            Arguments.of(
                "Checks filters after those that don't read well",
                "zero|at_least:1|km",
                Optional.of("km needs a distance, not a count")
            ),
            Arguments.of(
                "Finds nothing wrong with changes without a last issue",
                "three|change|percent",
                Optional.empty()
            )
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void shouldFindProblems(final String description, final String placeholder, final Optional<String> expected) {
        assertEquals(expected, VARIABLES.problem(placeholder));
    }
}
