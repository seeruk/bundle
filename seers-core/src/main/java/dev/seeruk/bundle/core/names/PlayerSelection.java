package dev.seeruk.bundle.core.names;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JavaOps;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A set of players chosen by UUID or username. Usernames ignore case, and are compared with the
 * last one the server saw each player use (see {@link PlayerNames#username}), so a username stops
 * matching a player who changes theirs.
 */
public final class PlayerSelection {
    public static final Codec<PlayerSelection> CODEC = Codec.STRING.listOf()
        .comapFlatMap(PlayerSelection::parse, PlayerSelection::entries);

    private final List<String> entries;
    private final Set<UUID> ids;
    // In lower case
    private final Set<String> usernames;

    private PlayerSelection(List<String> entries, Set<UUID> ids, Set<String> usernames) {
        this.entries = List.copyOf(entries);
        this.ids = Set.copyOf(ids);
        this.usernames = Set.copyOf(usernames);
    }

    /**
     * Throws if any entry isn't a UUID, and can't be a username.
     */
    public static PlayerSelection of(List<String> entries) {
        return parse(entries).getOrThrow(IllegalArgumentException::new);
    }

    private static DataResult<PlayerSelection> parse(List<String> entries) {
        final var ids = new HashSet<UUID>();
        final var usernames = new HashSet<String>();
        for (final var entry : entries) {
            final var id = uuid(entry);
            if (id.isPresent()) {
                ids.add(id.get());
            } else if (!entry.isEmpty() && StringUtil.isValidPlayerName(entry)) {
                usernames.add(entry.toLowerCase(Locale.ROOT));
            } else {
                return DataResult.error(() -> "Not a player's UUID or username: '" + entry + "'");
            }
        }
        return DataResult.success(new PlayerSelection(entries, ids, usernames));
    }

    // Only a UUID written in full, as Java reads one with digits missing as a different UUID
    private static Optional<UUID> uuid(String entry) {
        return UUIDUtil.STRING_CODEC.parse(JavaOps.INSTANCE, entry).result()
            .filter(id -> id.toString().equalsIgnoreCase(entry));
    }

    public List<String> entries() {
        return entries;
    }

    public boolean matches(ServerPlayer player) {
        return matches(player.level().getServer(), player.getUUID());
    }

    public boolean matches(MinecraftServer server, UUID id) {
        if (ids.contains(id)) {
            return true;
        }
        // Skips looking up the player's username when there are none to compare it with
        if (usernames.isEmpty()) {
            return false;
        }
        return PlayerNames.username(server, id)
            .filter(username -> usernames.contains(username.toLowerCase(Locale.ROOT)))
            .isPresent();
    }

    /**
     * A copy of the map, whose keys are players' UUIDs, leaving out the selection's players.
     */
    public <T> Map<UUID, T> leaveOutOf(MinecraftServer server, Map<UUID, T> byPlayer) {
        final var others = new HashMap<>(byPlayer);
        others.keySet().removeIf(id -> matches(server, id));
        return others;
    }
}
