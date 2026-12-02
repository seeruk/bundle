package dev.seeruk.bundle.core.stats;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.core.SeersCore;
import dev.seeruk.bundle.core.storage.KeyedWorldStorage;
import dev.seeruk.bundle.core.storage.WorldStorage;
import dev.seeruk.bundle.core.time.TimeCodecs;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static dev.seeruk.bundle.core.SeersCore.LOGGER;

/**
 * Saved copies of every player's stats, from {@link AllPlayerStats#read}, each standing for a
 * moment, e.g. when this month started. Comparing one with current stats (see {@link StatChanges})
 * says what's happened since.
 *
 * <p>Snapshots are kept for as long as something holds them. A holder is anything that needs one,
 * named so it's unique, e.g. {@code seers-leaders:monthly}. Holders can share a snapshot. A
 * snapshot nothing holds any more is kept until the server next starts, as the holders saved with
 * the world can still hold it until they're saved again.
 */
public final class StatSnapshots {
    // Which snapshot each holder holds, by the snapshot's ID. A snapshot's ID is independent of the
    // time it represents, as two periods can start in the same second with different totals.
    private static final WorldStorage<Map<String, UUID>> HOLDERS = WorldStorage.create(
        SeersCore.MOD_ID,
        "stat_snapshot_holders",
        Codec.unboundedMap(Codec.STRING, UUIDUtil.STRING_CODEC),
        Map::of
    );

    // Each snapshot, by its ID, each in its own file, so taking one doesn't save the others again
    private static final KeyedWorldStorage<Snapshot> SNAPSHOTS = KeyedWorldStorage.create(
        SeersCore.MOD_ID,
        "stat_snapshots",
        Snapshot.CODEC
    );

    /**
     * Every player's stats, as they were at a moment.
     *
     * @param at     The moment they stand for.
     * @param values Each player's stat values, by UUID.
     */
    public record Snapshot(Instant at, Map<UUID, Map<String, Integer>> values) {
        private static final Codec<Map<UUID, Map<String, Integer>>> VALUES_CODEC = Codec.unboundedMap(
            UUIDUtil.STRING_CODEC,
            Codec.unboundedMap(Codec.STRING, Codec.INT)
        );

        /**
         * Reads and writes snapshots. A snapshot that doesn't decode in full fails, rather than
         * giving the part that does, as any stat it left out would count from 0.
         */
        public static final Codec<Snapshot> CODEC = whole(RecordCodecBuilder.create(instance -> instance.group(
            TimeCodecs.INSTANT.fieldOf("at").forGetter(Snapshot::at),
            VALUES_CODEC.fieldOf("values").forGetter(Snapshot::values)
        ).apply(instance, Snapshot::new)));

        // The codec, but failing with no partial value whenever it gives an error. It's here, not
        // in `StatSnapshots`, so making `CODEC` doesn't initialize `SNAPSHOTS`, which uses it.
        private static <A> Codec<A> whole(Codec<A> codec) {
            return Codec.of(codec, new Decoder<>() {
                @Override
                public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
                    final var result = codec.decode(ops, input);
                    if (result instanceof DataResult.Error<Pair<A, T>> error) {
                        return DataResult.error(error.messageSupplier());
                    }
                    return result;
                }
            });
        }
    }

    private StatSnapshots() {}

    /**
     * Makes the holder hold a snapshot of players' current stats, standing for {@code at}.
     */
    public static void hold(MinecraftServer server, String holder, Instant at) {
        hold(server, holder, at, AllPlayerStats.read(server));
    }

    /**
     * Holds the stats captured for a period boundary. Reuses a snapshot if both its moment
     * and its stats match. The stats are kept without being copied, so they mustn't be changed
     * afterwards.
     */
    static void hold(MinecraftServer server, String holder, Instant at, Map<UUID, Map<String, Integer>> stats) {
        final var holders = HOLDERS.get(server);
        final var shared = sharedSnapshot(server, holders, at, stats);
        final var id = shared.orElseGet(UUID::randomUUID);
        if (id.equals(holders.get(holder))) {
            return;
        }
        if (shared.isEmpty()) {
            SNAPSHOTS.set(server, key(id), new Snapshot(at, unchangeable(stats)));
        }

        final var updated = new HashMap<>(holders);
        updated.put(holder, id);
        HOLDERS.set(server, Map.copyOf(updated));
    }

    /**
     * The snapshot the holder holds, if any.
     */
    public static Optional<Snapshot> held(MinecraftServer server, String holder) {
        return Optional.ofNullable(HOLDERS.get(server).get(holder)).flatMap(id -> SNAPSHOTS.get(server, key(id)));
    }

    /**
     * Stops the holder holding a snapshot, e.g. when what it was for has been removed.
     */
    public static void release(MinecraftServer server, String holder) {
        final var holders = HOLDERS.get(server);
        if (holders.containsKey(holder)) {
            final var updated = new HashMap<>(holders);
            updated.remove(holder);
            HOLDERS.set(server, Map.copyOf(updated));
        }
    }

    /**
     * Deletes the saved snapshots that nothing holds. It must run as the server starts, before
     * anything's held or released. The holders and the snapshots they hold are read from their
     * files, which must all decode in full for anything to be deleted. If the holders' file is
     * missing or doesn't, nothing is deleted. If a held snapshot's file is missing or doesn't, an
     * error naming its holders is logged too, so older snapshots are kept for recovering it by
     * hand. Only files named as snapshots are ever deleted, so other files in their folder (e.g. a
     * backup) are left alone.
     */
    public static void deleteUnheld(MinecraftServer server) {
        final var holders = HOLDERS.readSaved(server);
        if (holders.isEmpty()) {
            return;
        }

        final var held = holders.get().values().stream().map(StatSnapshots::key).collect(Collectors.toSet());
        final var unreadable = held.stream()
            .filter(key -> SNAPSHOTS.readSaved(server, key).isEmpty())
            .collect(Collectors.toSet());
        if (!unreadable.isEmpty()) {
            LOGGER.error(
                "Couldn't read the saved stat snapshots held by {}, so all snapshots are kept for recovery",
                holdersOf(holders.get(), unreadable)
            );
            return;
        }

        try {
            SNAPSHOTS.savedKeys(server).stream()
                .filter(key -> isSnapshotKey(key) && !held.contains(key))
                .forEach(key -> SNAPSHOTS.remove(server, key));
        } catch (IOException e) {
            LOGGER.warn("Couldn't list the saved stat snapshots, so any nothing holds are left until the next start", e);
        }
    }

    // The holders of the snapshots with the given keys, in order of name
    private static List<String> holdersOf(Map<String, UUID> holders, Set<String> keys) {
        return holders.entrySet().stream()
            .filter(entry -> keys.contains(key(entry.getValue())))
            .map(Map.Entry::getKey)
            .sorted()
            .toList();
    }

    // The ID of a held snapshot that stands for the same moment, with the same stats, if any
    private static Optional<UUID> sharedSnapshot(
        MinecraftServer server,
        Map<String, UUID> holders,
        Instant at,
        Map<UUID, Map<String, Integer>> stats
    ) {
        return holders.values().stream()
            .distinct()
            .filter(id -> SNAPSHOTS.get(server, key(id))
                .filter(snapshot -> snapshot.at().equals(at) && snapshot.values().equals(stats))
                .isPresent())
            .findFirst();
    }

    private static String key(UUID id) {
        return id.toString();
    }

    // Whether the key is one a snapshot could have, i.e. a UUID as `key` writes it
    private static boolean isSnapshotKey(String key) {
        try {
            return key(UUID.fromString(key)).equals(key);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // The stats, wrapped so they can't be changed through the snapshot, rather than copied, as
    // copying every player's stats costs much more
    private static Map<UUID, Map<String, Integer>> unchangeable(Map<UUID, Map<String, Integer>> values) {
        return Map.copyOf(values.entrySet().stream()
            .collect(Collectors.toMap(Map.Entry::getKey, entry -> Collections.unmodifiableMap(entry.getValue()))));
    }
}
