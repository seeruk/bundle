package dev.seeruk.bundle.resourcezones.reset;

import com.mojang.serialization.Codec;
import dev.seeruk.bundle.core.storage.PlayerStorage;
import dev.seeruk.bundle.resourcezones.ResourceZones;
import dev.seeruk.bundle.resourcezones.ResourceZonesConfig;
import dev.seeruk.bundle.resourcezones.api.ResourceZoneEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.portal.TeleportTransition;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static dev.seeruk.bundle.resourcezones.SeersResourceZones.LOGGER;
import static dev.seeruk.bundle.resourcezones.SeersResourceZones.MOD_ID;

/**
 * Detects resource zone resets (see {@link ResetHistory}), and moves players out of chunks that
 * were reset while they were away.
 *
 * <p>Zones are only reset while the server's stopped, so resets are found as the server starts,
 * before any chunks are loaded (which would regenerate them), by checking which generated chunks
 * are no longer stored in region files.
 */
public final class ZoneResets {
    // The reset count each player last saw, when they last joined
    private static final PlayerStorage<Integer> SEEN = PlayerStorage.create(MOD_ID, "resets_seen", Codec.INT, () -> 0);

    // Dimension -> its reset chunks, found as levels load, until the server's started. Concurrent,
    // as it's shared across levels.
    private static final Map<ResourceKey<Level>, Set<ChunkPos>> FOUND = new ConcurrentHashMap<>();

    // Where a stored chunk's status is, and where it was before 26.4
    private static final String STATUS = SerializableChunkData.STATUS_TAG;
    private static final String OLD_STATUS = "Status";

    private ZoneResets() {}

    /**
     * Returns an immutable snapshot of the reset history.
     */
    public static ResetHistory history(MinecraftServer server) {
        return ZoneResetData.get(server).snapshot();
    }

    /**
     * Remembers the chunk as generated, if it's in a zone.
     */
    public static void rememberGenerated(ServerLevel level, LevelChunk chunk) {
        final var server = level.getServer();
        final var dimension = level.dimension();
        final var pos = chunk.getPos();
        if (ResourceZones.contains(server, dimension, pos)) {
            ZoneResetData.get(server).rememberGenerated(dimension, pos);
        }
    }

    /**
     * Brings the dimension's generated chunks up to date with its zones, adding zone chunks that
     * are loaded, or stored fully generated, and dropping chunks that are no longer in a zone.
     */
    public static void refreshGenerated(MinecraftServer server, ResourceKey<Level> dimension) {
        final var level = server.getLevel(dimension);
        if (level == null) {
            return;
        }

        final var zone = ResourceZones.chunks(server, dimension);
        final var known = history(server).generated().in(dimension);
        final var loaded = zone.stream()
            .filter(chunk -> level.hasChunk(chunk.x(), chunk.z()))
            .collect(Collectors.toSet());
        final var unchecked = zone.stream()
            .filter(chunk -> !known.contains(chunk) && !loaded.contains(chunk))
            .collect(Collectors.toSet());
        final var unknown = RegionFiles.stored(RegionFiles.folder(server, dimension), unchecked);
        final var stored = fullyGenerated(level, unknown);

        final var existing = new HashSet<>(loaded);
        existing.addAll(stored);
        ZoneResetData.get(server).update(history -> history.withRefreshedGenerated(dimension, zone, existing));
    }

    /**
     * Which of the stored chunks were fully generated. Chunks next to generated ones are stored
     * part way through generating, though nobody's seen them. Every chunk's read is started before
     * waiting for any, so they aren't read one at a time.
     */
    private static Set<ChunkPos> fullyGenerated(ServerLevel level, Collection<ChunkPos> chunks) {
        final var reads = chunks.stream()
            .collect(Collectors.toMap(chunk -> chunk, chunk -> isFullyGenerated(level, chunk)));

        return reads.entrySet().stream()
            .filter(read -> read.getValue().join())
            .map(Map.Entry::getKey)
            .collect(Collectors.toSet());
    }

    /**
     * Whether the stored chunk was fully generated, once it's been read. If the chunk can't be
     * read, it isn't.
     */
    private static CompletableFuture<Boolean> isFullyGenerated(ServerLevel level, ChunkPos chunk) {
        final var fields = new CollectFields(
            new FieldSelector(StringTag.TYPE, STATUS),
            new FieldSelector(StringTag.TYPE, OLD_STATUS)
        );
        return level.getChunkSource().chunkScanner().scanChunk(chunk, fields)
            .thenApply(_ -> fields.getResult() instanceof CompoundTag found
                && chunkStatus(found) == ChunkStatus.FULL)
            .exceptionally(e -> {
                LOGGER.warn("Couldn't read the chunk {}, so it isn't counted as generated", chunk, e);
                return false;
            });
    }

    // The status in a stored chunk's tag. Chunks are only upgraded as they're loaded, so a chunk
    // saved by an older version, and not loaded since, still has its status under `OLD_STATUS`.
    private static ChunkStatus chunkStatus(CompoundTag chunk) {
        final var key = chunk.contains(STATUS) ? STATUS : OLD_STATUS;
        return chunk.read(key, ChunkStatus.CODEC).orElse(ChunkStatus.EMPTY);
    }

    /**
     * Finds the level's reset chunks, holding them until the server's started.
     */
    public static void findResets(MinecraftServer server, ServerLevel level) {
        final var dimension = level.dimension();
        final var history = history(server);
        final var generated = history.generated().in(dimension);
        if (generated.isEmpty()) {
            return;
        }

        final var reset = history.missing(
            dimension,
            RegionFiles.stored(RegionFiles.folder(server, dimension), generated)
        );
        if (!reset.isEmpty()) {
            FOUND.put(dimension, reset);
        }
    }

    /**
     * Records the reset chunks found as levels loaded (see {@link #findResets}), firing
     * {@link ResourceZoneEvents#RESET} if there were any.
     */
    public static void recordFoundResets(MinecraftServer server) {
        recordReset(server, Map.copyOf(FOUND));
        FOUND.clear();
    }

    /**
     * Records a reset of the given chunks, if there are any, and
     * fires {@link ResourceZoneEvents#RESET}.
     */
    public static void recordReset(MinecraftServer server, Map<ResourceKey<Level>, Set<ChunkPos>> chunks) {
        if (chunks.values().stream().allMatch(Set::isEmpty)) {
            return;
        }

        ZoneResetData.get(server).update(history -> history.withReset(chunks));
        ResourceZoneEvents.RESET.invoker().onReset(server, chunks);
    }

    /**
     * Moves the player (and anything they're riding) to their respawn point (or world spawn, if
     * they don't have one, or it's gone) if the chunk they're in was reset since they were last
     * here (see {@link #markResetsSeen}), and tells them why.
     */
    public static void moveIfChunkReset(ServerPlayer player, ResourceZonesConfig.Reset config) {
        final var level = player.level();
        if (history(level.getServer()).wasResetSince(level.dimension(), player.chunkPosition(), SEEN.get(player))) {
            // Without using up a respawn anchor's charge
            final var respawn = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);

            // A mount they're riding was saved with them, so it survived the reset, and comes too,
            // with them still riding it
            player.getRootVehicle().teleport(respawn);

            final var toRespawnPoint = player.getRespawnConfig() != null && !respawn.missingRespawnBlock();
            final var message = toRespawnPoint ? config.movedToRespawnPoint() : config.movedToSpawn();
            player.sendSystemMessage(message.format(Map.of()));
        }
    }

    /**
     * Notes that the player has seen every reset so far, e.g. once they've joined, so they're only
     * moved for resets after this.
     */
    public static void markResetsSeen(ServerPlayer player) {
        SEEN.set(player, history(player.level().getServer()).resets());
    }

    /**
     * Forgets any reset chunks found but not yet recorded, e.g. because the server stopped.
     */
    public static void clear() {
        FOUND.clear();
    }
}
