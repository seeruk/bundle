package dev.seeruk.bundle.core.stats;

import com.google.gson.JsonObject;
import dev.seeruk.bundle.core.benchmark.Benchmark;
import dev.seeruk.bundle.core.benchmark.SyntheticStats;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.ScoreHolder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.seeruk.bundle.core.testing.StatScores.addObjective;

public class AllPlayerStatsBenchmark {
    // Times reading every player's stats, as Leaders' refresh does, from stats files written for
    // made-up offline players with 700 stats each. It only runs when the benchmark task asks for
    // it (see `Benchmark.requested`), as it takes a while, and it deletes the files and objectives
    // afterwards.

    private static final int STATS_EACH = 700;

    // A scoreboard like a server with a few datapacks might have: some objectives that every fifth
    // player has a score in, and holders that aren't players (e.g. `#counter`) in each objective
    private static final int OBJECTIVES = 24;
    private static final int SCORED_EVERY = 5;
    private static final int OTHER_HOLDERS = 2_000;

    @GameTest
    public void readingEveryPlayersStats(GameTestHelper helper) {
        if (!Benchmark.requested()) {
            helper.succeed();
            return;
        }

        final var server = helper.getLevel().getServer();
        final var folder = server.getWorldPath(LevelResource.PLAYER_STATS_DIR);
        try {
            for (final var players : List.of(50, 200, 500)) {
                write(folder, SyntheticStats.players(players, STATS_EACH, 1));
                // With every file read already, as on every read after the first
                Benchmark.time("core.all_player_stats.read." + players + "_players", () -> AllPlayerStats.read(server));
                // With no file read yet, as just after the server starts
                Benchmark.time("core.all_player_stats.first_read." + players + "_players", () -> firstRead(server));
            }

            addScores(server, SyntheticStats.players(500, STATS_EACH, 1).keySet().stream().toList());
            Benchmark.time("core.all_player_stats.read_with_scores.500_players", () -> AllPlayerStats.read(server));
        } finally {
            delete(folder, SyntheticStats.players(500, STATS_EACH, 1).keySet().stream().toList());
            removeObjectives(server);
            AllPlayerStats.clear();
        }

        helper.succeed();
    }

    private static Map<UUID, Map<String, Integer>> firstRead(MinecraftServer server) {
        AllPlayerStats.clear();
        return AllPlayerStats.read(server);
    }

    // Writes each player's stats as Vanilla's stats files are written, e.g. turning
    // `minecraft.mined:minecraft.stone` into `"minecraft:mined": {"minecraft:stone": 5}`
    private static void write(Path folder, Map<UUID, Map<String, Integer>> stats) {
        try {
            Files.createDirectories(folder);
            for (final var player : stats.entrySet()) {
                final var byType = new JsonObject();
                player.getValue().forEach((name, value) -> {
                    final var separator = name.indexOf(':');
                    final var type = id(name.substring(0, separator));
                    if (!byType.has(type)) {
                        byType.add(type, new JsonObject());
                    }
                    byType.getAsJsonObject(type).addProperty(id(name.substring(separator + 1)), value);
                });

                final var file = new JsonObject();
                file.add("stats", byType);
                file.addProperty("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
                Files.writeString(folder.resolve(player.getKey() + ".json"), file.toString());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // Names every `SCORED_EVERY`th player, and gives them and `OTHER_HOLDERS` other holders a
    // score in each of `OBJECTIVES` new objectives
    private static void addScores(MinecraftServer server, List<UUID> players) {
        final var scoreboard = server.getScoreboard();
        for (var index = 0; index < OBJECTIVES; index++) {
            final var objective = addObjective(server, objectiveName(index));
            for (var player = 0; player < players.size(); player += SCORED_EVERY) {
                final var name = "benchmark_" + player;
                server.services().nameToIdCache().add(new NameAndId(players.get(player), name));
                scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(name), objective).set(player);
            }
            for (var other = 0; other < OTHER_HOLDERS; other++) {
                scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly("#other_" + other), objective).set(other);
            }
        }
    }

    private static void removeObjectives(MinecraftServer server) {
        final var scoreboard = server.getScoreboard();
        for (var index = 0; index < OBJECTIVES; index++) {
            final var objective = scoreboard.getObjective(objectiveName(index));
            if (objective != null) {
                scoreboard.removeObjective(objective);
            }
        }
    }

    private static String objectiveName(int index) {
        return "benchmark_" + index;
    }

    // A stat's part as an ID, e.g. `minecraft.stone` as `minecraft:stone`
    private static String id(String part) {
        return part.replaceFirst("\\.", ":");
    }

    private static void delete(Path folder, List<UUID> players) {
        try {
            for (final var player : players) {
                Files.deleteIfExists(folder.resolve(player + ".json"));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
