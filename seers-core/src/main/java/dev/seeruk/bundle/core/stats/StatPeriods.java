package dev.seeruk.bundle.core.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.core.SeersCore;
import dev.seeruk.bundle.core.storage.WorldStorage;
import dev.seeruk.bundle.core.time.Schedule;
import dev.seeruk.bundle.core.time.TimeCodecs;
import net.minecraft.server.MinecraftServer;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A mod's periods: stretches of time that stats are counted over, e.g. a week, each ending when its
 * {@link Schedule} comes round, when the next starts straight away. What's happened in a period is
 * players' current stats compared with a snapshot taken when it started (see {@link StatChanges}).
 *
 * <p>Periods that start at the same moment with identical stats share a snapshot, including across
 * mods (see {@link StatSnapshots}).
 */
public final class StatPeriods {
    // The schedule each period was started on, and in which time zone, by its full ID (e.g.
    // "seers-leaders:monthly"), so a change to either can be noticed. When it started is the moment
    // its snapshot stands for.
    private static final WorldStorage<Map<String, SavedSchedule>> SCHEDULES = WorldStorage.create(
        SeersCore.MOD_ID, "period_schedules", Codec.unboundedMap(Codec.STRING, SavedSchedule.CODEC), Map::of
    );

    // A schedule as a period was started on it. The zone matters as well as the schedule, as it
    // picks the moments the schedule comes round.
    private record SavedSchedule(Schedule schedule, ZoneId zone) {
        private static final Codec<SavedSchedule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Schedule.MAP_CODEC.forGetter(SavedSchedule::schedule),
            TimeCodecs.ZONE.fieldOf("timezone").forGetter(SavedSchedule::zone)
        ).apply(instance, SavedSchedule::new));

        // Whether the schedules come round at the same moments. Zones match if their rules do, so
        // another name for the same zone (e.g. "Etc/UTC" for "UTC") isn't a change.
        private boolean matches(SavedSchedule other) {
            return schedule.equals(other.schedule()) && zone.getRules().equals(other.zone().getRules());
        }
    }

    private final String modId;

    /**
     * What happened to a period when it was checked.
     */
    public enum Outcome {
        UNCHANGED,
        /** It started, quietly, without ending one before it. */
        STARTED,
        /** It ended, and the next one started. */
        ENDED
    }

    /**
     * A period that's ended.
     *
     * @param started           When it started.
     * @param ended             The moment its schedule came round, which it ended at.
     * @param missedWholePeriod Whether its schedule also came round in between, meaning at least
     *                          one whole period passed while the server wasn't running.
     */
    public record Ended(Instant started, Instant ended, boolean missedWholePeriod) {}

    private StatPeriods(String modId) {
        this.modId = modId;
    }

    /**
     * The mod's periods, kept apart from every other mod's.
     */
    public static StatPeriods of(String modId) {
        return new StatPeriods(modId);
    }

    /**
     * Ends the period if its schedule has come round since it started, and starts the next.
     * However many times the schedule has come round, it only ends once, as stats can't change
     * while the server isn't running. A period whose start can't be trusted (it never started, its
     * schedule or the clock's time zone has changed, or the clock went back past it) is started
     * again quietly, from now, so the first one is shorter.
     *
     * @param server   The server.
     * @param id       The period's ID, within the mod.
     * @param schedule When it ends.
     * @param clock    Says what time it is, in the schedule's time zone.
     * @param stats    Gives every player's stats as they are now (e.g. from
     *                 {@link AllPlayerStats#read}), which are only asked for once, if the period
     *                 starts or ends. They're what the next period starts from, so stats the
     *                 callback changes count in it. Memoizing them shares them with the callback.
     *                 They're kept without being copied, so they mustn't be changed afterwards.
     * @param ending   Given the period when it ends, while its stats can still be counted with
     *                 {@link #sinceStart}, before the next one starts.
     */
    public Outcome endIfDue(
        MinecraftServer server,
        String id,
        Schedule schedule,
        Clock clock,
        Supplier<Map<UUID, Map<String, Integer>>> stats,
        Consumer<Ended> ending
    ) {
        // Read once, so every part of the check agrees on what time it is
        final var now = ZonedDateTime.now(clock);

        // The last time the schedule came round (at or before now). If the period started before
        // this, the schedule's come round since, so it ends here.
        final var latest = schedule.latestAtOrBefore(now);
        final var started = started(server, id);
        final var configured = new SavedSchedule(schedule, now.getZone());
        final var saved = SCHEDULES.get(server).get(holder(id));

        // The new period is started from now, as that's when its stats are counted from. Starting
        // it from the schedule's last moment would claim it covered time that it didn't cover.
        if (started.isEmpty()
            || saved == null || !saved.matches(configured)
            || started.get().isAfter(now.toInstant())) {
            start(server, id, configured, secondOf(now), stats.get());
            return Outcome.STARTED;
        }

        if (!latest.isAfter(started.get())) {
            return Outcome.UNCHANGED;
        }

        rollOver(server, id, configured,
            new Ended(started.get(), latest, missedWholePeriod(schedule, started.get(), latest, now)), stats, ending);
        return Outcome.ENDED;
    }

    /**
     * Ends the period now, whatever its schedule says, and starts the next straight away, which
     * then ends when the schedule next comes round. Starts it instead, if it hasn't started.
     *
     * @param server   The server.
     * @param id       The period's ID, within the mod.
     * @param schedule When it normally ends.
     * @param clock    Says what time it is, which it ends at, in the schedule's time zone.
     * @param stats    Gives every player's stats as they are now, as with {@link #endIfDue}.
     * @param ending   Given the period, before the next one starts, as with {@link #endIfDue}.
     */
    public Outcome endNow(
        MinecraftServer server,
        String id,
        Schedule schedule,
        Clock clock,
        Supplier<Map<UUID, Map<String, Integer>>> stats,
        Consumer<Ended> ending
    ) {
        final var now = ZonedDateTime.now(clock);
        final var started = started(server, id);
        final var configured = new SavedSchedule(schedule, now.getZone());
        if (started.isEmpty()) {
            start(server, id, configured, secondOf(now), stats.get());
            return Outcome.STARTED;
        }

        rollOver(server, id, configured, new Ended(started.get(), secondOf(now), false), stats, ending);
        return Outcome.ENDED;
    }

    /**
     * When the period started, if it has.
     */
    public Optional<Instant> started(MinecraftServer server, String id) {
        return StatSnapshots.held(server, holder(id)).map(StatSnapshots.Snapshot::at);
    }

    /**
     * Each player's stats when the period started, if it has.
     */
    public Optional<Map<UUID, Map<String, Integer>>> atStart(MinecraftServer server, String id) {
        return StatSnapshots.held(server, holder(id)).map(StatSnapshots.Snapshot::values);
    }

    /**
     * The players who had stats when the period started, e.g. so players new since then can be
     * told apart. Nobody, until it has started.
     */
    public Set<UUID> playersAtStart(MinecraftServer server, String id) {
        return StatSnapshots.held(server, holder(id))
            .map(snapshot -> snapshot.values().keySet())
            .orElse(Set.of());
    }

    /**
     * Each player's stats, counting only what's happened since the period started. Nobody has any
     * until it has started.
     */
    public Map<UUID, Map<String, Long>> sinceStart(
        MinecraftServer server,
        String id,
        Map<UUID, Map<String, Integer>> stats
    ) {
        return StatSnapshots.held(server, holder(id))
            .map(snapshot -> StatChanges.since(stats, snapshot.values()))
            .orElse(Map.of());
    }

    /**
     * Forgets the mod's periods that aren't given, e.g. ones removed from its config, so their
     * snapshots can be deleted. Returns the IDs of those it forgot.
     */
    public List<String> forgetExcept(MinecraftServer server, Collection<String> ids) {
        final var prefix = modId + ":";
        final var forgotten = SCHEDULES.get(server).keySet().stream()
            .filter(holder -> holder.startsWith(prefix))
            .map(holder -> holder.substring(prefix.length()))
            .filter(id -> !ids.contains(id))
            .toList();
        if (forgotten.isEmpty()) {
            return forgotten;
        }

        forgotten.forEach(id -> StatSnapshots.release(server, holder(id)));
        SCHEDULES.update(
            server, schedules -> {
                final var kept = new HashMap<>(schedules);
                forgotten.forEach(id -> kept.remove(holder(id)));
                return Map.copyOf(kept);
            }
        );
        return forgotten;
    }

    // Period boundaries are reported to the second.
    private static Instant secondOf(ZonedDateTime now) {
        return now.toInstant().truncatedTo(ChronoUnit.SECONDS);
    }

    // Whether the schedule also came round between `started` and `latest`. The schedule's moment
    // just before `latest` is normally `started` itself.
    private static boolean missedWholePeriod(Schedule schedule, Instant started, Instant latest, ZonedDateTime now) {
        final var before = schedule.latestAtOrBefore(ZonedDateTime.ofInstant(latest.minusSeconds(1), now.getZone()));
        return before.isAfter(started);
    }

    private void rollOver(
        MinecraftServer server,
        String id,
        SavedSchedule schedule,
        Ended ended,
        Supplier<Map<UUID, Map<String, Integer>>> stats,
        Consumer<Ended> ending
    ) {
        // Stats changed by the callback belong to the new period.
        final var baseline = stats.get();
        ending.accept(ended);
        start(server, id, schedule, ended.ended(), baseline);
    }

    private void start(
        MinecraftServer server, String id, SavedSchedule schedule, Instant at, Map<UUID, Map<String, Integer>> baseline
    ) {
        StatSnapshots.hold(server, holder(id), at, baseline);
        SCHEDULES.update(
            server, schedules -> {
                final var updated = new HashMap<>(schedules);
                updated.put(holder(id), schedule);
                return Map.copyOf(updated);
            }
        );
    }

    // The period's full ID, which is also what holds its snapshot
    private String holder(String id) {
        return modId + ":" + id;
    }
}
