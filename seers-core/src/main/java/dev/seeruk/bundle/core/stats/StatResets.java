package dev.seeruk.bundle.core.stats;

import dev.seeruk.bundle.core.api.StatEvents;
import dev.seeruk.bundle.core.api.StatEvents.StatReset;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Fires {@link StatEvents#STATS_RESETTING} when players' stats are reset, i.e. go down.
 */
public final class StatResets {
    private StatResets() {}

    /**
     * Fires {@link StatEvents#STATS_RESETTING} for the player's Vanilla stat, if it's going down.
     *
     * @param player The player whose stat it is.
     * @param stat   The stat.
     * @param from   The stat's value before.
     * @param to     Its value after.
     */
    public static void fireForStatIfLower(ServerPlayer player, Stat<?> stat, int from, int to) {
        if (to < from) {
            fire(player.level().getServer(), Map.of(player.getUUID(), Map.of(stat.getName(), new StatReset(from, to))));
        }
    }

    /**
     * Returns the score, made to fire {@link StatEvents#STATS_RESETTING} once it's set lower, if
     * the score holder could be a player.
     *
     * @param server    The server whose scoreboard the score is on.
     * @param holder    The score's holder.
     * @param objective The score's objective.
     * @param score     The score, as Vanilla gives it.
     */
    public static ScoreAccess firingOnDrops(MinecraftServer server, ScoreHolder holder, Objective objective, ScoreAccess score) {
        if (isOtherEntity(holder)) {
            return score;
        }
        return new FiringOnDrops(server, holder, objective, score);
    }

    /**
     * Fires {@link StatEvents#STATS_RESETTING} for every player's score of the objective, which is
     * about to be removed.
     */
    public static void fireForObjective(MinecraftServer server, Objective objective) {
        final var stat = AllPlayerStats.SCOREBOARD_PREFIX + objective.getName();
        final var resets = new HashMap<UUID, Map<String, StatReset>>();
        for (final var score : server.getScoreboard().listPlayerScores(objective)) {
            AllPlayerStats.playerId(server, ScoreHolder.forNameOnly(score.owner()))
                .ifPresent(id -> resets.put(id, Map.of(stat, new StatReset(score.value(), 0))));
        }
        fire(server, resets);
    }

    /**
     * Fires {@link StatEvents#STATS_RESETTING} for the score holder's score of the objective, if
     * the score holder has one, and is a player, as that score is about to be removed.
     */
    public static void fireForScore(MinecraftServer server, ScoreHolder holder, Objective objective) {
        fireForRemoved(server, holder, objective::equals);
    }

    /**
     * Fires {@link StatEvents#STATS_RESETTING} for every score the score holder has, if it has any,
     * and is a player, as those scores are about to be removed.
     */
    public static void fireForHolder(MinecraftServer server, ScoreHolder holder) {
        fireForRemoved(server, holder, objective -> true);
    }

    // Whether the score holder is an entity other than a player. Vanilla resets the scores of
    // every one that dies, so they're passed over before looking for players.
    private static boolean isOtherEntity(ScoreHolder holder) {
        return holder instanceof Entity && !(holder instanceof Player);
    }

    private static void fireForRemoved(MinecraftServer server, ScoreHolder holder, Predicate<Objective> objectives) {
        if (isOtherEntity(holder)) {
            return;
        }

        final var scores = AllPlayerStats.holderScores(server.getScoreboard(), holder, objectives);
        if (scores.isEmpty()) {
            return;
        }
        AllPlayerStats.playerId(server, holder).ifPresent(id -> fire(server, Map.of(id, toZero(scores))));
    }

    private static void fireForDrop(MinecraftServer server, ScoreHolder holder, Objective objective, StatReset reset) {
        AllPlayerStats.playerId(server, holder).ifPresent(id -> fire(
            server,
            Map.of(id, Map.of(AllPlayerStats.SCOREBOARD_PREFIX + objective.getName(), reset))
        ));
    }

    // The scores as resets to 0, as they are when removed
    private static Map<String, StatReset> toZero(Map<String, Integer> scores) {
        final var resets = new HashMap<String, StatReset>();
        scores.forEach((name, value) -> resets.put(name, new StatReset(value, 0)));
        return resets;
    }

    private static void fire(MinecraftServer server, Map<UUID, Map<String, StatReset>> resets) {
        if (resets.isEmpty()) {
            return;
        }

        StatEvents.STATS_RESETTING.invoker().onStatsResetting(server, resets);
    }

    // Vanilla's score, firing the event once it's set lower. Everything else is left to Vanilla's.
    private record FiringOnDrops(
        MinecraftServer server,
        ScoreHolder holder,
        Objective objective,
        ScoreAccess score
    ) implements ScoreAccess {
        @Override
        public int get() {
            return score.get();
        }

        @Override
        public void set(int value) {
            final var was = score.get();
            score.set(value);
            if (value < was) {
                fireForDrop(server, holder, objective, new StatReset(was, value));
            }
        }

        @Override
        public boolean locked() {
            return score.locked();
        }

        @Override
        public void unlock() {
            score.unlock();
        }

        @Override
        public void lock() {
            score.lock();
        }

        @Override
        public @Nullable Component display() {
            return score.display();
        }

        @Override
        public void display(@Nullable Component display) {
            score.display(display);
        }

        @Override
        public void numberFormatOverride(@Nullable NumberFormat numberFormat) {
            score.numberFormatOverride(numberFormat);
        }
    }
}
