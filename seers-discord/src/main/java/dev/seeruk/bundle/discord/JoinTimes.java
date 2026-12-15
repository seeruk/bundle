package dev.seeruk.bundle.discord;

import net.minecraft.server.level.ServerPlayer;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * When each online player joined.
 */
final class JoinTimes {
    private static final Map<UUID, Instant> JOINED = new ConcurrentHashMap<>();

    private JoinTimes() {}

    /**
     * Records that the player joined just now.
     */
    static void recordJoin(ServerPlayer player) {
        JOINED.put(player.getUUID(), Instant.now());
    }

    /**
     * Forgets when the player joined.
     */
    static void forget(ServerPlayer player) {
        JOINED.remove(player.getUUID());
    }

    /**
     * How long the player's been online, if their join was recorded.
     */
    static Optional<Duration> connectedFor(ServerPlayer player) {
        return Optional.ofNullable(JOINED.get(player.getUUID()))
            .map(joined -> Duration.between(joined, Instant.now()));
    }
}
