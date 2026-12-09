package dev.seeruk.bundle.nicks;

import com.mojang.serialization.Codec;
import dev.seeruk.bundle.core.storage.WorldStorage;
import dev.seeruk.bundle.nicks.api.NicksEvents;
import dev.seeruk.bundle.nicks.mixin.CachedUserNameToIdResolverAccessor;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static dev.seeruk.bundle.nicks.SeersNicks.MOD_ID;

/**
 * Stores, looks up, and changes players' nicknames.
 */
public final class Nicknames {
    private static final WorldStorage<Map<UUID, Nickname>> STORAGE = WorldStorage.create(
        MOD_ID,
        "nicknames",
        Codec.unboundedMap(UUIDUtil.STRING_CODEC, Nickname.CODEC),
        Map::of
    );

    // Formatted nicknames, so looking one up (which happens for every chat message) doesn't need to
    // parse anything or touch world data. Concurrent, as names are looked up from many threads.
    private static final Map<UUID, Formatted> FORMATTED = new ConcurrentHashMap<>();

    private Nicknames() {}

    /**
     * Formats every stored nickname, replacing any formatted before.
     */
    public static void load(MinecraftServer server) {
        FORMATTED.clear();
        STORAGE.get(server).forEach((id, nickname) -> FORMATTED.put(id, new Formatted(nickname.format())));
    }

    public static void clear() {
        FORMATTED.clear();
    }

    /**
     * The player's formatted nickname, without the prefix.
     */
    public static Optional<Component> get(UUID id) {
        return Optional.ofNullable(FORMATTED.get(id)).map(Formatted::nickname);
    }

    /**
     * The player's formatted nickname with the prefix, as it's shown in place of their name.
     */
    public static Optional<Component> displayName(UUID id) {
        return Optional.ofNullable(FORMATTED.get(id)).map(Formatted::displayName);
    }

    /**
     * Sets the player's nickname, if it's allowed (see {@link Nickname#validate}). A new nickname
     * is saved, the player's tab list name is updated, and {@link NicksEvents#CHANGED} is fired.
     * A nickname that's the same as the player's current one is only saved if {@code trusted} has
     * changed, and doesn't fire the event.
     *
     * @param server  The server the player's on, or has played on.
     * @param player  The player whose nickname is being set, who may be offline.
     * @param input   The nickname as it was typed, including any formatting tags.
     * @param trusted Whether an admin is setting it, who can use any formatting, and anyone's
     *                username or nickname.
     */
    public static NickEditResult set(MinecraftServer server, NameAndId player, String input, boolean trusted) {
        final var nickname = new Nickname(input, trusted);
        final var formatted = nickname.format();

        final var failure = Nickname.validate(
            formatted,
            trusted,
            name -> isOtherUsername(server, player, name),
            name -> isOtherNickname(player, name)
        );
        if (failure.isPresent()) {
            return failure.get();
        }

        final var original = get(player.id());
        final var result = new NickEditResult.Edited(original, Optional.of(formatted));
        final var unchanged = original.map(formatted::equals).orElse(false);
        final var stored = Optional.ofNullable(STORAGE.get(server).get(player.id()));
        if (unchanged && stored.map(Nickname::trusted).equals(Optional.of(trusted))) {
            // Nothing to save, and no event, as the nickname hasn't changed
            return result;
        }

        // Saved even if it looks the same, when whether an admin set it has changed
        STORAGE.update(
            server, all -> {
                final var updated = new HashMap<>(all);
                updated.put(player.id(), nickname);
                return Map.copyOf(updated);
            }
        );
        FORMATTED.put(player.id(), new Formatted(formatted));

        return unchanged ? result : notifyChanged(server, player, result);
    }

    /**
     * Removes the player's nickname, if they have one, updating their tab list name and
     * firing {@link NicksEvents#CHANGED}.
     */
    public static NickEditResult reset(MinecraftServer server, NameAndId player) {
        final var original = get(player.id());
        if (original.isEmpty()) {
            return new NickEditResult.NoNickname();
        }

        STORAGE.update(
            server, all -> {
                final var updated = new HashMap<>(all);
                updated.remove(player.id());
                return Map.copyOf(updated);
            }
        );
        FORMATTED.remove(player.id());

        return notifyChanged(server, player, new NickEditResult.Edited(original, Optional.empty()));
    }

    /**
     * Resets any nickname a player set that is, or looks like, the username of a player who's just
     * joined, as it was set before the server knew about them, and tells its owner with
     * {@code released} if they're online. Nicknames set by admins are left alone.
     */
    public static void releaseUsername(MinecraftServer server, NameAndId joined, TextTemplate released) {
        // Nicknames other players set themselves that look like the joined player's username
        final var username = Nickname.skeleton(joined.name());
        final var clashing = STORAGE.get(server).entrySet().stream()
            .filter(entry -> !entry.getKey().equals(joined.id()) && !entry.getValue().trusted())
            .map(Map.Entry::getKey)
            .filter(id -> skeleton(id).equals(Optional.of(username)))
            .toList();

        for (final var id : clashing) {
            reset(server, owner(server, id));

            final var owner = server.getPlayerList().getPlayer(id);
            if (owner != null) {
                owner.sendSystemMessage(released.format(Map.of()));
            }
        }
    }

    /**
     * The nickname's owner, named from the server's cache. The cache may have forgotten them if
     * they haven't played in a long time, so their UUID stands in for their name then.
     */
    private static NameAndId owner(MinecraftServer server, UUID id) {
        return server.services().nameToIdCache().get(id).orElseGet(() -> new NameAndId(id, id.toString()));
    }

    private static NickEditResult.Edited notifyChanged(MinecraftServer server, NameAndId player, NickEditResult.Edited result) {
        NicksTabList.refresh(server, player.id());
        NicksEvents.CHANGED.invoker().onNickChanged(server, player, result.original(), result.edited());

        return result;
    }

    /**
     * Returns true if the name is, or looks like (see {@link Nickname#skeleton}), the username of
     * another player who's online, or that the server has cached (e.g. because they've played here
     * before, or an admin has looked them up).
     */
    private static boolean isOtherUsername(MinecraftServer server, NameAndId player, String name) {
        final var skeleton = Nickname.skeleton(name);
        if (skeleton.equals(Nickname.skeleton(player.name()))) {
            return false;
        }

        final var online = server.getPlayerList().getPlayers().stream()
            .anyMatch(other -> Nickname.skeleton(other.getGameProfile().name()).equals(skeleton));
        if (online) {
            return true;
        }

        return server.services().nameToIdCache() instanceof CachedUserNameToIdResolverAccessor cache
            && cache.getProfilesByName().keySet().stream().anyMatch(username -> Nickname.skeleton(username).equals(skeleton));
    }

    /**
     * Returns true if the name is, or looks like (see {@link Nickname#skeleton}), another player's
     * nickname, ignoring formatting.
     */
    private static boolean isOtherNickname(NameAndId player, String name) {
        final var skeleton = Nickname.skeleton(name);
        return FORMATTED.entrySet().stream()
            .anyMatch(entry -> !entry.getKey().equals(player.id()) && entry.getValue().skeleton().equals(skeleton));
    }

    // The skeleton of the player's nickname (see `Nickname.skeleton`), if they have one
    private static Optional<String> skeleton(UUID id) {
        return Optional.ofNullable(FORMATTED.get(id)).map(Formatted::skeleton);
    }

    /**
     * A formatted nickname, its prefixed display name, and its skeleton (see
     * {@link Nickname#skeleton}), so lookups don't build anything.
     */
    private record Formatted(Component nickname, Component displayName, String skeleton) {
        private Formatted(Component nickname) {
            this(nickname, Nickname.prefixed(nickname), Nickname.skeleton(nickname.getString()));
        }
    }
}
