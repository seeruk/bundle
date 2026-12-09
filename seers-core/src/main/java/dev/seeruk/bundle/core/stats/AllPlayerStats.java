package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.mixin.StatsCounterAccessor;
import dev.seeruk.bundle.core.names.PlayerNames;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Reads every player's stats, whether they're online or not, for use with {@link StatSelection}.
 * Vanilla stats are named by their scoreboard criterion (e.g.
 * {@code minecraft.mined:minecraft.stone}), and scoreboard
 * scores as {@code scoreboard:<objective>}.
 */
public final class AllPlayerStats {
    public static final String SCOREBOARD_PREFIX = "scoreboard:";

    // Offline players' stats can't change, so each file is only read again once it's been saved.
    // Concurrent, as it can be read from many threads.
    private static final Map<UUID, FileStats> OFFLINE = new ConcurrentHashMap<>();

    private record FileStats(FileTime modified, Map<String, Integer> values) {}

    private AllPlayerStats() {}

    /**
     * Returns each player's stat values by UUID, for every player who's online or has a stats file.
     * Scores are only included for score holders named after one of those players. None of the
     * maps can be changed, so they can be kept without being copied.
     */
    public static Map<UUID, Map<String, Integer>> read(MinecraftServer server) {
        final var values = new HashMap<UUID, Map<String, Integer>>();
        final var online = server.getPlayerList().getPlayers();
        final var onlineIds = online.stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());

        final var offlineIds = offlineIds(server, onlineIds);
        // Forgets players who've come online, or whose files are gone
        OFFLINE.keySet().retainAll(offlineIds);

        // `offlineIds` leaves out online players, so no player's added twice
        offlineIds.forEach(id -> fileStats(server, id).ifPresent(stats -> values.put(id, stats)));
        online.forEach(player -> values.put(
            player.getUUID(),
            Collections.unmodifiableMap(statValues(player.getStats()))
        ));

        scores(server, values.keySet()).forEach((id, scored) -> values.put(id, withScores(values.get(id), scored)));
        return Collections.unmodifiableMap(values);
    }

    /**
     * The UUID of the player the score holder is named after (by their current username, ignoring
     * case), if they're online or have a stats file, as {@link #read} matches scores to players.
     * The stats folder isn't listed, and only the server's own records are checked, so it's quick
     * for score holders that aren't players.
     */
    public static Optional<UUID> playerId(MinecraftServer server, ScoreHolder holder) {
        final var name = holder.getScoreboardName();
        return PlayerNames.id(server, name)
            .filter(id -> PlayerNames.username(server, id).filter(name::equalsIgnoreCase).isPresent())
            .filter(id -> server.getPlayerList().getPlayer(id) != null || Files.exists(statsFile(server, id)));
    }

    /**
     * The selection's exact stat names (see {@link StatSelection#exactNames()}) that aren't a
     * Vanilla stat or a scoreboard objective, e.g. typos. Objectives may not exist yet on a new
     * world, until the mods that add them start.
     */
    public static List<String> unknownNames(MinecraftServer server, StatSelection selection) {
        return selection.exactNames().stream()
            .filter(name -> name.startsWith(SCOREBOARD_PREFIX)
                ? server.getScoreboard().getObjective(name.substring(SCOREBOARD_PREFIX.length())) == null
                : ObjectiveCriteria.byName(name).isEmpty())
            .toList();
    }

    /**
     * Forgets the cached stats from files, e.g. when the server stops.
     */
    public static void clear() {
        OFFLINE.clear();
    }

    private static Path statsFolder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.PLAYER_STATS_DIR);
    }

    private static Set<UUID> offlineIds(MinecraftServer server, Set<UUID> onlineIds) {
        try (final var files = Files.list(statsFolder(server))) {
            return files
                .map(path -> path.getFileName().toString())
                .filter(name -> name.endsWith(".json"))
                .flatMap(name -> parseId(name.substring(0, name.length() - ".json".length())).stream())
                .filter(id -> !onlineIds.contains(id))
                .collect(Collectors.toSet());
        } catch (IOException e) {
            return Set.of(); // No stats saved yet
        }
    }

    private static Optional<UUID> parseId(String name) {
        try {
            return Optional.of(UUID.fromString(name));
        } catch (IllegalArgumentException e) {
            return Optional.empty(); // Not a stats file Vanilla still uses
        }
    }

    private static Path statsFile(MinecraftServer server, UUID id) {
        return statsFolder(server).resolve(id + ".json");
    }

    private static Optional<Map<String, Integer>> fileStats(MinecraftServer server, UUID id) {
        final var path = statsFile(server, id);
        try {
            final var modified = Files.getLastModifiedTime(path);
            final var cached = OFFLINE.get(id);
            if (cached != null && cached.modified().equals(modified)) {
                return Optional.of(cached.values());
            }

            final var stats = Map.copyOf(statValues(new ServerStatsCounter(server, path)));
            OFFLINE.put(id, new FileStats(modified, stats));
            return Optional.of(stats);
        } catch (IOException e) {
            return Optional.empty(); // Removed since it was listed
        }
    }

    private static Map<String, Integer> statValues(StatsCounter counter) {
        final var values = new HashMap<String, Integer>();
        ((StatsCounterAccessor) counter).getStats().object2IntEntrySet()
            .forEach(entry -> values.put(entry.getKey().getName(), entry.getIntValue()));
        return values;
    }

    // Each player's scoreboard scores, named with `SCOREBOARD_PREFIX`, by UUID, for the players who
    // have any. Score holders are matched to players by username, ignoring case.
    private static Map<UUID, Map<String, Integer>> scores(MinecraftServer server, Set<UUID> players) {
        final var idsByName = new HashMap<String, UUID>();
        players.forEach(id -> PlayerNames.username(server, id).ifPresent(name -> idsByName.put(
            name.toLowerCase(Locale.ROOT),
            id
        )));

        final var scoreboard = server.getScoreboard();
        final var scores = new HashMap<UUID, Map<String, Integer>>();
        for (final var holder : scoreboard.getTrackedPlayers()) {
            final var id = idsByName.get(holder.getScoreboardName().toLowerCase(Locale.ROOT));
            if (id == null) {
                continue;
            }

            final var held = holderScores(scoreboard, holder, objective -> true);
            if (!held.isEmpty()) {
                scores.computeIfAbsent(id, ignored -> new HashMap<>()).putAll(held);
            }
        }
        return scores;
    }

    /**
     * The score holder's scores of the objectives, named with {@link #SCOREBOARD_PREFIX}, as
     * {@link #read} gives them.
     */
    static Map<String, Integer> holderScores(Scoreboard scoreboard, ScoreHolder holder, Predicate<Objective> objectives) {
        final var scores = new HashMap<String, Integer>();
        for (final var score : scoreboard.listPlayerScores(holder).object2IntEntrySet()) {
            if (objectives.test(score.getKey())) {
                scores.put(SCOREBOARD_PREFIX + score.getKey().getName(), score.getIntValue());
            }
        }
        return scores;
    }

    // The stats with the scores added, as a new map that can't be changed
    private static Map<String, Integer> withScores(Map<String, Integer> stats, Map<String, Integer> scores) {
        final var combined = new HashMap<>(stats);
        combined.putAll(scores);
        return Collections.unmodifiableMap(combined);
    }
}
