package dev.seeruk.bundle.core.storage;

import com.mojang.serialization.Codec;
import dev.seeruk.bundle.core.mixin.SavedDataStorageAccessor;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class KeyedWorldStorageGameTest {
    // Each test has its own storage, as the data is shared by the whole test server
    private static KeyedWorldStorage<String> storage(String folder) {
        return KeyedWorldStorage.create("seers-core-gametest", folder, Codec.STRING);
    }

    @GameTest
    public void hasNothingUntilSomethingIsSaved(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var storage = storage("keyed_nothing");

        helper.assertValueEqual(storage.get(server, "1"), Optional.empty(), "value");
        helper.assertFalse(storage.exists(server, "1"), "Key with no value exists");
        helper.succeed();
    }

    @GameTest
    public void keepsEachKeysValueApart(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var storage = storage("keyed_apart");

        storage.set(server, "1", "first");
        storage.set(server, "2", "second");
        storage.set(server, "1", "first again");

        helper.assertValueEqual(storage.get(server, "1"), Optional.of("first again"), "first key");
        helper.assertValueEqual(storage.get(server, "2"), Optional.of("second"), "second key");
        helper.succeed();
    }

    @GameTest
    public void existsOnceSetEvenBeforeItsSaved(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var storage = storage("keyed_exists");

        // Asking first remembers the key has nothing, which setting the key has to replace
        helper.assertFalse(storage.exists(server, "1"), "Key existed before it was set");
        storage.get(server, "1");
        storage.set(server, "1", "set");

        helper.assertTrue(storage.exists(server, "1"), "Key didn't exist once set");
        helper.succeed();
    }

    @GameTest
    public void savedKeysAreOnlyThoseWithAFile(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var storage = storage("keyed_saved");
        storage.set(server, "1", "saved");
        storage.set(server, "2", "removed");
        server.overworld().getDataStorage().saveAndJoin();

        storage.set(server, "3", "not saved yet");
        storage.remove(server, "2");

        helper.assertValueEqual(storage.savedKeys(server), Set.of("1"), "saved keys");
        helper.succeed();
    }

    @GameTest
    public void savesOverEarlierSavesLeavingOnlyTheSavedFile(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var storage = storage("keyed_whole");
        final var dataStorage = server.overworld().getDataStorage();
        storage.set(server, "1", "saved");
        dataStorage.saveAndJoin();

        storage.set(server, "1", "saved again");
        dataStorage.saveAndJoin();

        helper.assertValueEqual(storage.readSaved(server, "1"), Optional.of("saved again"), "saved value");
        final var folder = Identifier.fromNamespaceAndPath("seers-core-gametest", "keyed_whole")
            .resolveAgainst(((SavedDataStorageAccessor) dataStorage).getDataFolder());
        try (final var files = Files.list(folder)) {
            helper.assertValueEqual(
                files.map(file -> file.getFileName().toString()).toList(),
                List.of("1.dat"),
                "files"
            );
        }
        helper.succeed();
    }

    @GameTest
    public void removedKeysHaveNothing(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var storage = storage("keyed_removed");
        storage.set(server, "1", "set");

        storage.remove(server, "1");

        helper.assertValueEqual(storage.get(server, "1"), Optional.empty(), "value");
        helper.assertFalse(storage.exists(server, "1"), "Removed key exists");
        helper.succeed();
    }

    @GameTest
    public void removingWhileSavingLeavesNoFile(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var storage = storage("keyed_removed_while_saving");
        final var dataStorage = server.overworld().getDataStorage();
        storage.set(server, "1", "set");
        final var saving = dataStorage.scheduleSave();

        storage.remove(server, "1");
        saving.join();

        helper.assertValueEqual(storage.readSaved(server, "1"), Optional.empty(), "saved value");
        helper.succeed();
    }
}
