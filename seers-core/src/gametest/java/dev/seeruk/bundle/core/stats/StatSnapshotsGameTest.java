package dev.seeruk.bundle.core.stats;

import com.mojang.serialization.Codec;
import dev.seeruk.bundle.core.SeersCore;
import dev.seeruk.bundle.core.mixin.SavedDataStorageAccessor;
import dev.seeruk.bundle.core.storage.KeyedWorldStorage;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.Stats;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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

    // The IDs of the snapshots saved to disk, from their files
    private static Set<String> savedSnapshots(MinecraftServer server) throws IOException {
        return KeyedWorldStorage.create(SeersCore.MOD_ID, "stat_snapshots", Codec.PASSTHROUGH).savedKeys(server);
    }

    private static void save(MinecraftServer server) {
        server.overworld().getDataStorage().saveAndJoin();
    }

    // The files of the snapshot a holder held, and of the one that replaced it
    private record Replacement(Path previous, Path current) {}

    // Makes the holder hold a snapshot, then another, saving after each, so both have files
    private static Replacement saveReplacement(MinecraftServer server, String holder) throws IOException {
        StatSnapshots.hold(server, holder, uniqueMoment());
        save(server);
        final var previous = savedSnapshot(server, holder);
        StatSnapshots.hold(server, holder, uniqueMoment());
        save(server);
        return new Replacement(previous, savedSnapshot(server, holder));
    }

    // The file of the snapshot the holder holds, as the saved holders say
    private static Path savedSnapshot(MinecraftServer server, String holder) throws IOException {
        final var index = NbtIo.readCompressed(savedDataFile(server, "stat_snapshot_holders"), NbtAccounter.unlimitedHeap());
        final var id = index.getCompoundOrEmpty("data").getString(holder).orElseThrow();
        return savedDataFile(server, "stat_snapshots/" + id);
    }

    private static Path savedDataFile(MinecraftServer server, String name) {
        final var storage = (SavedDataStorageAccessor) server.overworld().getDataStorage();
        return storage.invokeGetDataFile(SeersCore.id(name));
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
    public void holdingAnUnheldMomentAgainTakesNewSnapshot(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var first = uniqueMoment();
        player.awardStat(Stats.CUSTOM.get(Stats.JUMP), 3);
        StatSnapshots.hold(server, "test:moves", first);

        // Moving the holder leaves nothing holding the first moment
        StatSnapshots.hold(server, "test:moves", uniqueMoment());

        // Holding the first moment again takes a new snapshot, as only held snapshots are shared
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
    public void deleteUnheldOnlyDeletesSavedSnapshotsNothingHolds(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        // Saved first, so only this test's snapshots are saved after
        save(server);
        final var before = savedSnapshots(server);
        StatSnapshots.hold(server, "test:deletes", uniqueMoment());
        StatSnapshots.hold(server, "test:keeps", uniqueMoment());
        save(server);
        final var saved = new HashSet<>(savedSnapshots(server));
        saved.removeAll(before);

        // Moving the holder leaves its first snapshot unheld, but still saved
        StatSnapshots.hold(server, "test:deletes", uniqueMoment());
        save(server);
        helper.assertTrue(savedSnapshots(server).containsAll(saved), "An unheld snapshot was deleted early");

        StatSnapshots.deleteUnheld(server);

        saved.retainAll(savedSnapshots(server));
        helper.assertValueEqual(saved.size(), 1, "saved snapshots left");
        helper.assertTrue(StatSnapshots.held(server, "test:keeps").isPresent(), "A held snapshot was deleted");
        helper.assertTrue(StatSnapshots.held(server, "test:deletes").isPresent(), "A moved holder lost its snapshot");
        helper.succeed();
    }

    @GameTest
    public void deleteUnheldKeepsOldSnapshotsIfAHeldOneIsMissing(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var replacement = saveReplacement(server, "test:missing");
        final var contents = Files.readAllBytes(replacement.current());
        try {
            // As if saving it had failed, though the saved holders still hold it
            Files.delete(replacement.current());
            StatSnapshots.deleteUnheld(server);

            helper.assertTrue(Files.exists(replacement.previous()), "The old snapshot was deleted");
        } finally {
            Files.write(replacement.current(), contents);
        }
        helper.succeed();
    }

    @GameTest
    public void deleteUnheldKeepsOldSnapshotsIfAHeldOneIsCutOff(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var replacement = saveReplacement(server, "test:cut_off");
        final var contents = Files.readAllBytes(replacement.current());
        try {
            // As if the server stopped part-way through saving it, leaving only a gzip header
            Files.write(replacement.current(), new byte[] {0x1f, (byte) 0x8b});
            StatSnapshots.deleteUnheld(server);

            helper.assertTrue(Files.exists(replacement.previous()), "The old snapshot was deleted");
        } finally {
            Files.write(replacement.current(), contents);
        }
        helper.succeed();
    }

    @GameTest
    public void deleteUnheldKeepsOldSnapshotsIfTheHoldersPartlyDecode(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var replacement = saveReplacement(server, "test:partial_index");
        final var index = savedDataFile(server, "stat_snapshot_holders");
        final var contents = Files.readAllBytes(index);
        try {
            // A holder Vanilla would drop on loading, keeping the rest, so the replacement would
            // look like the only snapshot still held
            final var corrupted = NbtIo.readCompressed(index, NbtAccounter.unlimitedHeap());
            corrupted.getCompound("data").orElseThrow().putString("test:invalid", "invalid snapshot id");
            NbtIo.writeCompressed(corrupted, index);

            StatSnapshots.deleteUnheld(server);

            helper.assertTrue(Files.exists(replacement.previous()), "The old snapshot was deleted");
        } finally {
            Files.write(index, contents);
        }
        helper.succeed();
    }

    @GameTest
    public void deleteUnheldOnlyDeletesSnapshotFiles(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var backup = savedDataFile(server, "stat_snapshots/backup");
        final var folder = savedDataFile(server, "stat_snapshots/" + UUID.randomUUID());
        Files.createDirectories(backup.getParent());
        Files.writeString(backup, "Kept");
        Files.createDirectory(folder);
        try {
            final var replacement = saveReplacement(server, "test:other_files");
            StatSnapshots.deleteUnheld(server);

            helper.assertFalse(Files.exists(replacement.previous()), "The unheld snapshot wasn't deleted");
            helper.assertTrue(Files.exists(backup), "A file not named as a snapshot was deleted");
            helper.assertTrue(Files.isDirectory(folder), "A folder named as a snapshot was deleted");
        } finally {
            Files.deleteIfExists(backup);
            Files.deleteIfExists(folder);
        }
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
