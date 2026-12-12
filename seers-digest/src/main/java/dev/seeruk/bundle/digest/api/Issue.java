package dev.seeruk.bundle.digest.api;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.core.time.TimeCodecs;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * One issue of the digest, as numbers rather than text, which its book is laid out from. Players
 * are kept by UUID, and named when its book is laid out. Players excluded when it was published are
 * left out, other than as the killers in other players' deaths.
 *
 * @param number        Which issue it is, from 1.
 * @param title         The digest's title it was published under, e.g. "Seer's Digest".
 * @param author        Who it was published by.
 * @param started       When the time it covers started, i.e. when the last issue was published.
 * @param ended         When the time it covers ended, i.e. when it was published.
 * @param groups        Each stat group's results, by the group's ID.
 * @param activePlayers Everyone whose stats went up, or who any moments are about, in that time.
 * @param newPlayers    Active players who had no stats before that time started.
 * @param moments       What happened in that time that isn't a stat, e.g. deaths.
 */
public record Issue(
    int number,
    String title,
    String author,
    Instant started,
    Instant ended,
    Map<String, GroupResult> groups,
    List<UUID> activePlayers,
    List<UUID> newPlayers,
    Moments moments
) {
    public static final Codec<Issue> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.INT.fieldOf("number").forGetter(Issue::number),
        Codec.STRING.fieldOf("title").forGetter(Issue::title),
        Codec.STRING.fieldOf("author").forGetter(Issue::author),
        TimeCodecs.INSTANT.fieldOf("started").forGetter(Issue::started),
        TimeCodecs.INSTANT.fieldOf("ended").forGetter(Issue::ended),
        Codec.unboundedMap(Codec.STRING, GroupResult.CODEC).fieldOf("groups").forGetter(Issue::groups),
        UUIDUtil.STRING_CODEC.listOf().fieldOf("active_players").forGetter(Issue::activePlayers),
        UUIDUtil.STRING_CODEC.listOf().fieldOf("new_players").forGetter(Issue::newPlayers),
        Moments.CODEC.fieldOf("moments").forGetter(Issue::moments)
    ).apply(instance, Issue::new));

    /**
     * The stat group's results, or {@link GroupResult#EMPTY} if it has none, e.g. if it was added
     * after the issue was published.
     */
    public GroupResult group(String id) {
        return groups.getOrDefault(id, GroupResult.EMPTY);
    }

    /**
     * A stat group's results for the issue.
     *
     * @param total   Everyone's totals added together.
     * @param players Everyone who scored, highest first.
     */
    public record GroupResult(long total, List<PlayerTotal> players) {
        /** The results of a group nobody scored in. */
        public static final GroupResult EMPTY = new GroupResult(0, List.of());

        public static final Codec<GroupResult> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("total").forGetter(GroupResult::total),
            PlayerTotal.CODEC.listOf().fieldOf("players").forGetter(GroupResult::players)
        ).apply(instance, GroupResult::new));
    }

    /**
     * @param player Who it is.
     * @param value  Their total for the issue.
     */
    public record PlayerTotal(UUID player, long value) {
        public static final Codec<PlayerTotal> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(PlayerTotal::player),
            Codec.LONG.fieldOf("value").forGetter(PlayerTotal::value)
        ).apply(instance, PlayerTotal::new));
    }

    /**
     * Things that happened, rather than stats that went up, oldest first.
     *
     * @param deaths       Every player death the game showed a message for.
     * @param advancements Every advancement the game announced.
     * @param firsts       Everything that happened for the first time on the server.
     */
    public record Moments(List<Death> deaths, List<Earned> advancements, List<First> firsts) {
        public static final Moments EMPTY = new Moments(List.of(), List.of(), List.of());

        public static final Codec<Moments> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Death.CODEC.listOf().fieldOf("deaths").forGetter(Moments::deaths),
            Earned.CODEC.listOf().fieldOf("advancements").forGetter(Moments::advancements),
            First.CODEC.listOf().fieldOf("firsts").forGetter(Moments::firsts)
        ).apply(instance, Moments::new));

        public Moments withDeath(Death death) {
            return new Moments(append(deaths, List.of(death)), advancements, firsts);
        }

        public Moments withAdvancement(Earned earned) {
            return new Moments(deaths, append(advancements, List.of(earned)), firsts);
        }

        public Moments withFirsts(List<First> added) {
            if (added.isEmpty()) {
                return this;
            }
            return new Moments(deaths, advancements, append(firsts, added));
        }

        /**
         * The moments that aren't about any of the matching players. Someone else's death stays,
         * even if one of the matching players killed them.
         */
        public Moments without(Predicate<UUID> players) {
            return new Moments(
                deaths.stream().filter(death -> !players.test(death.player())).toList(),
                advancements.stream().filter(earned -> !players.test(earned.player())).toList(),
                firsts.stream().filter(first -> !players.test(first.player())).toList()
            );
        }

        private static <T> List<T> append(List<T> list, List<T> items) {
            final var appended = new ArrayList<>(list);
            appended.addAll(items);
            return List.copyOf(appended);
        }

        /**
         * Everyone any of the moments are about.
         */
        public Set<UUID> players() {
            final var players = new HashSet<UUID>();
            deaths.forEach(death -> players.add(death.player()));
            advancements.forEach(earned -> players.add(earned.player()));
            firsts.forEach(first -> players.add(first.player()));
            return players;
        }
    }

    /**
     * A player dying.
     *
     * @param player       Who died.
     * @param cause        The damage type's ID, e.g. {@code minecraft:fall}.
     * @param killer       The ID of the type of entity credited with killing them, if any, e.g.
     *                     {@code minecraft:warden}, as in Vanilla's death messages.
     * @param killerPlayer The player credited with killing them, if it was a player.
     * @param message      Their death message.
     * @param at           When they died.
     */
    public record Death(
        UUID player,
        String cause,
        Optional<String> killer,
        Optional<UUID> killerPlayer,
        DeathMessage message,
        Instant at
    ) {
        public static final Codec<Death> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Death::player),
            Codec.STRING.fieldOf("cause").forGetter(Death::cause),
            Codec.STRING.optionalFieldOf("killer").forGetter(Death::killer),
            UUIDUtil.STRING_CODEC.optionalFieldOf("killer_player").forGetter(Death::killerPlayer),
            DeathMessage.CODEC.fieldOf("message").forGetter(Death::message),
            TimeCodecs.INSTANT.fieldOf("at").forGetter(Death::at)
        ).apply(instance, Death::new));
    }

    /**
     * A death message, as Vanilla's translation key and arguments, with players kept by UUID.
     *
     * @param key  The translation key, e.g. {@code death.attack.mob}, or {@code %s} for a message
     *             that isn't translated, with the message as its one argument.
     * @param args What's filled in to it, in order.
     */
    public record DeathMessage(String key, List<Arg> args) {
        public static final Codec<DeathMessage> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("key").forGetter(DeathMessage::key),
            Arg.CODEC.listOf().fieldOf("args").forGetter(DeathMessage::args)
        ).apply(instance, DeathMessage::new));

        /**
         * One of a death message's arguments: a player, or anything else, as it was.
         */
        public sealed interface Arg {
            // Written as `{"player": <uuid>}` or `{"text": <component>}`
            Codec<Arg> CODEC = Codec.either(
                UUIDUtil.STRING_CODEC.fieldOf("player").codec(),
                ComponentSerialization.CODEC.fieldOf("text").codec()
            ).xmap(
                either -> either.map(Player::new, Text::new),
                arg -> switch (arg) {
                    case Player player -> Either.left(player.player());
                    case Text text -> Either.right(text.text());
                }
            );

            record Player(UUID player) implements Arg {}

            record Text(Component text) implements Arg {}
        }
    }

    /**
     * A player earning an advancement.
     *
     * @param player      Who earned it.
     * @param advancement Its ID, e.g. {@code minecraft:story/mine_stone}.
     * @param at          When they earned it.
     */
    public record Earned(UUID player, String advancement, Instant at) {
        public static final Codec<Earned> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Earned::player),
            Codec.STRING.fieldOf("advancement").forGetter(Earned::advancement),
            TimeCodecs.INSTANT.fieldOf("at").forGetter(Earned::at)
        ).apply(instance, Earned::new));
    }

    /**
     * Something happening for the first time on the server.
     *
     * @param player Who it happened to.
     * @param what   What happened: {@code advancement:<id>} for earning an advancement,
     *               {@code killer:<entity type>} for being killed by a kind of entity,
     *               {@code killer_cause:<damage type>/<entity type>} for being killed by a kind of
     *               entity by a cause, or {@code cause_of_death:<damage type>} for dying of a
     *               cause with no killer.
     * @param at     When it happened.
     */
    public record First(UUID player, String what, Instant at) {
        public static final Codec<First> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(First::player),
            Codec.STRING.fieldOf("what").forGetter(First::what),
            TimeCodecs.INSTANT.fieldOf("at").forGetter(First::at)
        ).apply(instance, First::new));
    }
}
