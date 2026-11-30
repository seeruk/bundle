package dev.seeruk.bundle.digest.lectern;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.core.storage.WorldStorage;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static dev.seeruk.bundle.digest.SeersDigest.MOD_ID;

/**
 * Copies that players have taken from lecterns, counted for each player. Only one issue's copies
 * are kept at a time.
 */
public final class Copies {
    private static final WorldStorage<Taken> TAKEN = WorldStorage.create(
        MOD_ID, "copies", Taken.CODEC, () -> new Taken(0, Map.of())
    );

    private Copies() {}

    /**
     * How many copies of the issue the player has taken.
     */
    public static int taken(MinecraftServer server, int issue, UUID player) {
        final var taken = TAKEN.get(server);
        return taken.issue() == issue ? taken.players().getOrDefault(player, 0) : 0;
    }

    /**
     * Counts a copy of the issue taken by the player. Copies of any other issue are forgotten.
     */
    public static void recordTaken(MinecraftServer server, int issue, UUID player) {
        TAKEN.update(
            server, taken -> {
                final var players = new HashMap<>(taken.issue() == issue ? taken.players() : Map.of());
                players.merge(player, 1, Integer::sum);
                return new Taken(issue, Map.copyOf(players));
            }
        );
    }

    /**
     * @param issue   The issue copies were taken of.
     * @param players How many copies each player took.
     */
    private record Taken(int issue, Map<UUID, Integer> players) {
        private static final Codec<Taken> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("issue").forGetter(Taken::issue),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).fieldOf("players").forGetter(Taken::players)
        ).apply(instance, Taken::new));
    }
}
