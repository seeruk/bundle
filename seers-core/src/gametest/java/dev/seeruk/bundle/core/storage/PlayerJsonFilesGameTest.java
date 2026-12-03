package dev.seeruk.bundle.core.storage;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class PlayerJsonFilesGameTest {
    // Each test's player has a random UUID, so the files with their UUID are their own

    // The names of the player's files in the folder
    private static List<String> filesOf(Path folder, ServerPlayer player) throws IOException {
        try (final var files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString())
                .filter(name -> name.startsWith(player.getStringUUID()))
                .toList();
        }
    }

    @GameTest
    public void savesStatsLeavingOnlyTheStatsFile(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var folder = server.getWorldPath(LevelResource.PLAYER_STATS_DIR);
        final var file = folder.resolve(player.getStringUUID() + ".json");
        try {
            player.awardStat(Stats.JUMP, 3);
            player.getStats().save();
            player.awardStat(Stats.JUMP, 2);
            player.getStats().save();

            final var saved = new ServerStatsCounter(server, file);
            helper.assertValueEqual(saved.getValue(Stats.CUSTOM.get(Stats.JUMP)), 5, "saved jumps");
            helper.assertValueEqual(filesOf(folder, player), List.of(file.getFileName().toString()), "files");
        } finally {
            Files.deleteIfExists(file);
        }
        helper.succeed();
    }

    @GameTest
    public void savesAdvancementsLeavingOnlyTheAdvancementsFile(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var folder = server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR);
        final var file = folder.resolve(player.getStringUUID() + ".json");
        final var root = server.getAdvancements().get(Identifier.withDefaultNamespace("story/root"));
        try {
            // Saved first, so the second save has a file to replace
            player.getAdvancements().save();
            player.getAdvancements().award(root, "crafting_table");
            player.getAdvancements().save();

            helper.assertTrue(Files.readString(file).contains("minecraft:story/root"), "Advancement wasn't saved");
            helper.assertValueEqual(filesOf(folder, player), List.of(file.getFileName().toString()), "files");
        } finally {
            Files.deleteIfExists(file);
        }
        helper.succeed();
    }
}
