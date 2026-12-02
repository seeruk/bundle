package dev.seeruk.bundle.core.stats;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.stats.Stats;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class StatSnapshotsGameTest {
    // Snapshots are shared by the whole server, so each test uses its own holders and moments.

    private static final String JUMP = "minecraft.custom:minecraft.jump";

    // How many unique moments have been handed out
    private static final AtomicLong MOMENTS = new AtomicLong();

    // A moment nothing else holds a snapshot of. Real snapshots are for recent moments, so these
    // start in 1970.
    private static Instant uniqueMoment() {
        return Instant.ofEpochSecond(MOMENTS.getAndIncrement());
    }

    // Fails the test unless the change is refused, i.e. throws an UnsupportedOperationException,
    // saying `what` could be changed
    private static void assertRefused(GameTestHelper helper, String what, Runnable change) {
        try {
            change.run();
        } catch (UnsupportedOperationException e) {
            return;
        }
        throw helper.assertionException(what + " could be changed");
    }

    @GameTest
    public void holdTakesSnapshotOfCurrentStats(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var at = uniqueMoment();
        player.awardStat(Stats.CUSTOM.get(Stats.JUMP), 3);

        StatSnapshots.hold(server, "test:takes", at);

        // A snapshot keeps stats as they were read, so stats gained after it's taken aren't in the
        // snapshot
        player.awardStat(Stats.CUSTOM.get(Stats.JUMP), 2);

        final var snapshot = StatSnapshots.held(server, "test:takes");
        helper.assertValueEqual(snapshot.map(StatSnapshots.Snapshot::at), Optional.of(at), "moment");
        helper.assertValueEqual(
            snapshot.map(found -> found.values().getOrDefault(player.getUUID(), Map.of()).get(JUMP)),
            Optional.of(3),
            "jumps"
        );
        helper.succeed();
    }

    @GameTest
    public void holdersOfTheSameMomentAndStatsShareSnapshot(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var at = uniqueMoment();

        player.awardStat(Stats.CUSTOM.get(Stats.JUMP), 3);
        StatSnapshots.hold(server, "test:shares_first", at);
        StatSnapshots.hold(server, "test:shares_second", at);

        helper.assertTrue(
            StatSnapshots.held(server, "test:shares_first").orElseThrow()
                == StatSnapshots.held(server, "test:shares_second").orElseThrow(),
            "The holders should share the same snapshot"
        );
        helper.succeed();
    }

    @GameTest
    public void holdingAnotherMomentDeletesUnheldSnapshot(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var first = uniqueMoment();
        player.awardStat(Stats.CUSTOM.get(Stats.JUMP), 3);
        StatSnapshots.hold(server, "test:moves", first);

        // Moving the holder leaves nothing holding the first moment, so its snapshot is deleted
        StatSnapshots.hold(server, "test:moves", uniqueMoment());

        // Holding the first moment again takes a new snapshot, as the old one was deleted
        player.awardStat(Stats.CUSTOM.get(Stats.JUMP), 2);
        StatSnapshots.hold(server, "test:moves_again", first);

        helper.assertValueEqual(
            StatSnapshots.held(server, "test:moves_again").map(found -> found.values().get(player.getUUID()).get(JUMP)),
            Optional.of(5),
            "jumps"
        );
        helper.succeed();
    }

    @GameTest
    public void releaseStopsHolding(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        StatSnapshots.hold(server, "test:releases", uniqueMoment());

        StatSnapshots.release(server, "test:releases");

        helper.assertValueEqual(StatSnapshots.held(server, "test:releases"), Optional.empty(), "snapshot");
        helper.succeed();
    }

    @GameTest
    public void snapshotsCantBeChanged(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        player.awardStat(Stats.CUSTOM.get(Stats.JUMP), 1);
        StatSnapshots.hold(server, "test:unchanged", uniqueMoment());

        final var values = StatSnapshots.held(server, "test:unchanged").orElseThrow().values();
        assertRefused(helper, "A snapshot's players", () -> values.remove(player.getUUID()));
        assertRefused(helper, "A snapshot's player stats", () -> values.get(player.getUUID()).put(JUMP, 100));
        helper.succeed();
    }
}
