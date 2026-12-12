package dev.seeruk.bundle.digest;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JavaOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.core.names.PlayerSelection;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.storage.WorldStorage;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.api.Issue.DeathMessage.Arg;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.Team;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import static dev.seeruk.bundle.digest.SeersDigest.LOGGER;
import static dev.seeruk.bundle.digest.SeersDigest.MOD_ID;

/**
 * Moments (see {@link Issue.Moments}): things that happen, rather than stats that go up, kept until
 * the next issue is published.
 */
public final class Moments {
    // What's happened since the last issue
    private static final WorldStorage<Issue.Moments> PENDING = WorldStorage.create(
        MOD_ID, "moments", Issue.Moments.CODEC, () -> Issue.Moments.EMPTY
    );

    private static final String KILLED_BY = "minecraft.killed_by:";

    // Everything that's ever happened on the server, other than to excluded players, as
    // `First.what` keys, kept forever, so only the first time each happens is a first. Seeded once
    // with what happened before Digest was added.
    private static final WorldStorage<Seen> SEEN = WorldStorage.create(
        MOD_ID, "firsts", Seen.CODEC, () -> new Seen(false, Set.of())
    );

    /**
     * @param seeded Whether what happened before Digest was added has been added to it.
     * @param keys   Everything that's happened, as {@code First.what} keys.
     */
    private record Seen(boolean seeded, Set<String> keys) {
        private static final Codec<Seen> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("seeded").forGetter(Seen::seeded),
            Codec.STRING.listOf().<Set<String>>xmap(Set::copyOf, List::copyOf).fieldOf("keys").forGetter(Seen::keys)
        ).apply(instance, Seen::new));

        private Seen with(Collection<String> happened) {
            final var updated = new HashSet<>(keys);
            updated.addAll(happened);
            return new Seen(seeded, Set.copyOf(updated));
        }
    }

    private Moments() {}

    /**
     * Records a player's death, with its death message, and the first it makes, if any. A death
     * with a killer is the first death to its kind of killer, or if that's happened before, the
     * first time that kind of killer killed by its cause. A death with no killer is the first death
     * of its cause. A death whose message isn't shown to everyone (e.g. on a team that hides them)
     * isn't recorded, but still counts when spotting firsts, so a later death isn't the first.
     * An excluded player's death isn't recorded, or counted when spotting firsts, so a later death
     * can still be the first.
     */
    public static void recordDeath(
        ServerPlayer player,
        DamageSource source,
        Component message,
        PlayerSelection excluded,
        Clock clock
    ) {
        if (excluded.matches(player)) {
            return;
        }

        final var cause = source.typeHolder().unwrapKey().map(key -> key.identifier().toString()).orElse("unknown");
        // Whoever Vanilla credits, as in its killed_by stats and death messages, so a player
        // knocked off a cliff by a skeleton was killed by the skeleton
        final var credited = Optional.ofNullable(player.getKillCredit());
        final var killer = credited.map(entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
        final var keys = killer
            .map(found -> List.of("killer:" + found, "killer_cause:" + cause + "/" + found))
            .orElseGet(() -> List.of("cause_of_death:" + cause));

        final var team = player.getTeam();
        if (team != null && team.getDeathMessageVisibility() != Team.Visibility.ALWAYS) {
            markSeen(player.level().getServer(), keys);
            return;
        }

        final var at = clock.instant();
        final var killerPlayer = credited.filter(Player.class::isInstance).map(Player.class::cast);

        final var players = new HashMap<Component, UUID>();
        players.put(player.getDisplayName(), player.getUUID());
        killerPlayer.ifPresent(found -> players.put(found.getDisplayName(), found.getUUID()));

        final var death = new Issue.Death(
            player.getUUID(),
            cause,
            killer,
            killerPlayer.map(Player::getUUID),
            deathMessage(message, players),
            at
        );

        record(player, at, keys, moments -> moments.withDeath(death));
    }

    /**
     * The death message as it's kept, with each argument that's one of the players' display names
     * kept as that player, so it can be shown with their name as it is when it's read.
     *
     * @param message The death message, as Vanilla made it.
     * @param players The players it could name, by their display names.
     */
    static Issue.DeathMessage deathMessage(Component message, Map<Component, UUID> players) {
        if (!(message.getContents() instanceof TranslatableContents translatable)) {
            return new Issue.DeathMessage("%s", List.of(new Arg.Text(message)));
        }

        final var args = Arrays.stream(translatable.getArgs()).<Arg>map(arg -> {
            if (!(arg instanceof Component component)) {
                return new Arg.Text(Component.literal(String.valueOf(arg)));
            }
            return Optional.ofNullable(players.get(component))
                .<Arg>map(Arg.Player::new)
                .orElseGet(() -> new Arg.Text(component));
        }).toList();
        return new Issue.DeathMessage(translatable.getKey(), args);
    }

    /**
     * Records a player earning an advancement, and whether they're the first on the server to.
     * Nothing's recorded for an excluded player, so whoever earns it next can still be the first.
     */
    public static void recordAdvancement(
        ServerPlayer player,
        AdvancementHolder advancement,
        PlayerSelection excluded,
        Clock clock
    ) {
        if (excluded.matches(player)) {
            return;
        }

        final var at = clock.instant();
        final var id = advancement.id().toString();
        final var earned = new Issue.Earned(player.getUUID(), id, at);

        record(player, at, List.of("advancement:" + id), moments -> moments.withAdvancement(earned));
    }

    /**
     * The first time Digest runs on a world, notes everything players have already done, so none of
     * it counts as a first later: the advancements they've earned, from their advancement files,
     * and the kinds of entity that have killed them, from their stats. Vanilla doesn't keep what
     * players died of (e.g. falling), so causes, and the causes each killer has killed by, can
     * still be firsts once, after Digest is added to an existing world. What excluded players have
     * done isn't noted, so it can still be a first.
     */
    public static void seed(MinecraftServer server, PlayerSelection excluded) {
        final var seen = SEEN.get(server);
        if (seen.seeded()) {
            return;
        }

        SEEN.set(server, new Seen(true, seen.with(existing(server, excluded)).keys()));
    }

    /**
     * Everything players have already done that could be a first, as {@code First.what} keys,
     * leaving out what excluded players have done.
     */
    static Set<String> existing(MinecraftServer server, PlayerSelection excluded) {
        final var keys = new HashSet<String>();
        earnedAdvancements(server, excluded).forEach(id -> keys.add("advancement:" + id));
        for (final var stats : excluded.leaveOutOf(server, AllPlayerStats.read(server)).values()) {
            stats.keySet().forEach(name ->
                killerFromStat(name).ifPresent(killer -> keys.add("killer:" + killer)));
        }
        return keys;
    }

    /**
     * Everything that's happened since the last issue.
     */
    public static Issue.Moments pending(MinecraftServer server) {
        return PENDING.get(server);
    }

    /**
     * Forgets everything that's happened since the last issue, when the next issue starts.
     */
    public static void forget(MinecraftServer server) {
        PENDING.set(server, Issue.Moments.EMPTY);
    }

    // Records a moment, which `add` adds to the pending moments, with a first for the first of its
    // keys (broadest first) that's never happened before, so a moment makes one first at most. All
    // of its keys have happened from then on.
    private static void record(ServerPlayer player, Instant at, List<String> keys, UnaryOperator<Issue.Moments> add) {
        final var server = player.level().getServer();
        final var seen = SEEN.get(server).keys();
        final var firsts = keys.stream()
            .filter(key -> !seen.contains(key))
            .findFirst()
            .map(key -> List.of(new Issue.First(player.getUUID(), key, at)))
            .orElse(List.of());

        markSeen(server, keys);
        PENDING.update(server, moments -> add.apply(moments).withFirsts(firsts));
    }

    private static void markSeen(MinecraftServer server, List<String> keys) {
        final var seen = SEEN.get(server);
        if (!seen.keys().containsAll(keys)) {
            SEEN.set(server, seen.with(keys));
        }
    }

    // The kind of entity a killed-by stat is for, e.g. "minecraft.killed_by:minecraft.spider" is
    // for "minecraft:spider", as the stat's name uses a dot where the entity's ID has a colon
    static Optional<String> killerFromStat(String statName) {
        if (!statName.startsWith(KILLED_BY)) {
            return Optional.empty();
        }

        return Optional.of(statName.substring(KILLED_BY.length()).replaceFirst("\\.", ":"));
    }

    // Every advancement the game announces that any player has earned, from their saved files,
    // leaving out excluded players
    private static Set<String> earnedAdvancements(MinecraftServer server, PlayerSelection excluded) {
        try (final var files = Files.list(server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR))) {
            return files
                .filter(file -> file.getFileName().toString().endsWith(".json"))
                .filter(file -> !isExcluded(server, file, excluded))
                .flatMap(file -> finishedAdvancements(file).stream())
                .filter(id -> announced(server, id))
                .collect(Collectors.toSet());
        } catch (IOException e) {
            return Set.of(); // No advancements saved yet
        }
    }

    // Whether the saved file is an excluded player's, as each is named after its player's UUID
    private static boolean isExcluded(MinecraftServer server, Path file, PlayerSelection excluded) {
        final var name = file.getFileName().toString().replace(".json", "");
        return UUIDUtil.STRING_CODEC.parse(JavaOps.INSTANCE, name).result()
            .filter(id -> excluded.matches(server, id))
            .isPresent();
    }

    // The advancements a player's file says they've finished, by ID
    private static Set<String> finishedAdvancements(Path file) {
        try {
            final var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            return json.entrySet().stream()
                .filter(entry -> entry.getValue().isJsonObject())
                .filter(entry -> {
                    final var done = entry.getValue().getAsJsonObject().get("done");
                    return done != null && done.getAsBoolean();
                })
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Couldn't read advancements from {}, so they can still be firsts", file, e);
            return Set.of();
        }
    }

    // Whether it's an advancement the game announces, as only those are recorded
    private static boolean announced(MinecraftServer server, String id) {
        return Optional.ofNullable(Identifier.tryParse(id))
            .map(parsed -> server.getAdvancements().get(parsed))
            .flatMap(advancement -> advancement.value().display())
            .map(DisplayInfo::announceToChat)
            .orElse(false);
    }
}
