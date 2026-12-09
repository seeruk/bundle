package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.api.StatEvents.StatReset;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class StatChangesTest {
    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();

    @Test
    void countsHowMuchStatsWentUp() {
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("jumps", 10, "mined", 4)),
            Map.of(PLAYER, Map.of("jumps", 7, "mined", 4)),
            Map.of()
        );

        assertEquals(Map.of(PLAYER, Map.of("jumps", 3L)), changes);
    }

    @Test
    void countsNewStatsFromZero() {
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("jumps", 10)),
            Map.of(PLAYER, Map.of()),
            Map.of()
        );

        assertEquals(Map.of(PLAYER, Map.of("jumps", 10L)), changes);
    }

    @Test
    void countsNewPlayersFromZero() {
        final var changes = StatChanges.since(Map.of(PLAYER, Map.of("jumps", 10)), Map.of(), Map.of());

        assertEquals(Map.of(PLAYER, Map.of("jumps", 10L)), changes);
    }

    @Test
    void countsStatsThatWentDownUnseenFromZero() {
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("scoreboard:reset", 2)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of()
        );

        // Went down without a recorded reset, so it counts from 0, and has counted 2 since
        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 2L)), changes);
    }

    @Test
    void keepsWhatAResetStatCountedWhileItHasNoValue() {
        // Reset after counting 30, and not set again since
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("jumps", 4)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 30L))
        );

        assertEquals(Map.of(PLAYER, Map.of("jumps", 4L, "scoreboard:reset", 30L)), changes);
    }

    @Test
    void comparesBothEndsOfTheScoreboardRange() {
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("scoreboard:gain", Integer.MAX_VALUE, "scoreboard:loss", Integer.MIN_VALUE)),
            Map.of(PLAYER, Map.of("scoreboard:gain", Integer.MIN_VALUE, "scoreboard:loss", Integer.MAX_VALUE)),
            Map.of()
        );

        assertEquals(Map.of(PLAYER, Map.of("scoreboard:gain", 4_294_967_295L)), changes);
    }

    @Test
    void countsResetStatsOnTopOfWhatTheyCountedBefore() {
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("scoreboard:reset", 4)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 30L))
        );

        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 34L)), changes);
    }

    @Test
    void keepsWhatAStatCountedBeforeItsReset() {
        final var resets = StatChanges.withResets(
            Map.of(PLAYER, Map.of("scoreboard:reset", new StatReset(80, 0))),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of()
        );

        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 30L)), resets);
    }

    @Test
    void addsUpWhatAStatCountedAcrossResets() {
        // Reset once after counting 30, then again after counting 5 more
        final var resets = StatChanges.withResets(
            Map.of(PLAYER, Map.of("scoreboard:reset", new StatReset(5, 0))),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 30L))
        );

        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 35L)), resets);
    }

    @Test
    void keepsWhatAStatThatWentDownCountedFromZeroBeforeItsReset() {
        // Set lower than it started, to 20, without being seen
        final var resets = StatChanges.withResets(
            Map.of(PLAYER, Map.of("scoreboard:reset", new StatReset(20, 0))),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of()
        );

        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 20L)), resets);
    }

    @Test
    void countsOnFromWhatAStatWasSetLowerTo() {
        // Counted 30, then set lower to 60
        final var resets = StatChanges.withResets(
            Map.of(PLAYER, Map.of("scoreboard:reset", new StatReset(80, 60))),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of()
        );
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("scoreboard:reset", 65)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            resets
        );

        // Its 30, and 5 more since
        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 35L)), changes);
    }

    @Test
    void countsOnFromWhatAStatWasSetLowerToBelowItsStart() {
        // Counted nothing, then set lower than it started, to 40, and gained 5 since
        final var resets = StatChanges.withResets(
            Map.of(PLAYER, Map.of("scoreboard:reset", new StatReset(50, 40))),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            Map.of()
        );
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("scoreboard:reset", 45)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 50)),
            resets
        );

        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 5L)), changes);
    }

    @Test
    void neverKeepsLessThanNothingCounted() {
        // Went down unseen to -5, so it's counted nothing, then set lower to -10
        final var resets = StatChanges.withResets(
            Map.of(PLAYER, Map.of("scoreboard:reset", new StatReset(-5, -10))),
            Map.of(PLAYER, Map.of("scoreboard:reset", 3)),
            Map.of()
        );
        final var changes = StatChanges.since(
            Map.of(PLAYER, Map.of("scoreboard:reset", -3)),
            Map.of(PLAYER, Map.of("scoreboard:reset", 3)),
            resets
        );

        // The 7 gained since it was set lower
        assertEquals(Map.of(PLAYER, Map.of("scoreboard:reset", 7L)), changes);
    }

    @Test
    void keepsOtherStatsResets() {
        final var resets = StatChanges.withResets(
            Map.of(PLAYER, Map.of("scoreboard:reset", new StatReset(8, 0))),
            Map.of(PLAYER, Map.of("scoreboard:reset", 5)),
            Map.of(PLAYER, Map.of("scoreboard:other", 4L), OTHER, Map.of("scoreboard:reset", 9L))
        );

        assertEquals(
            Map.of(
                PLAYER, Map.of("scoreboard:reset", 3L, "scoreboard:other", 4L),
                OTHER, Map.of("scoreboard:reset", 9L)
            ),
            resets
        );
    }
}
