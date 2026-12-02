package dev.seeruk.bundle.leaders;

import com.google.common.base.Suppliers;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.stats.StatPeriods;
import dev.seeruk.bundle.leaders.LeadersConfig.Period;
import dev.seeruk.bundle.leaders.api.LeaderEvents;
import net.minecraft.server.MinecraftServer;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.seeruk.bundle.leaders.SeersLeaders.LOGGER;
import static dev.seeruk.bundle.leaders.SeersLeaders.MOD_ID;

/**
 * Periods (see {@link Period}): the stretches of time that periodic categories count stats in.
 */
public final class Periods {
    private static final StatPeriods PERIODS = StatPeriods.of(MOD_ID);

    private Periods() {}

    /**
     * Each player's stats, counting only what's happened since the period started. Nobody has any
     * until it has started.
     */
    public static Map<UUID, Map<String, Integer>> sinceStart(
        MinecraftServer server,
        String period,
        Map<UUID, Map<String, Integer>> stats
    ) {
        return PERIODS.sinceStart(server, period, stats);
    }

    /**
     * Ends any period a category uses whose schedule has come round since it started, with its
     * results, and starts the next (see {@link StatPeriods#endIfDue}). If any started or ended,
     * every category is ranked again. Periods no category uses aren't kept track of, as they'd
     * never have any results.
     */
    public static void endIfDue(MinecraftServer server, LeadersConfig config, Clock clock) {
        // Read once, only if a period starts or ends, and shared by every period and the ranking
        final var stats = Suppliers.memoize(() -> AllPlayerStats.read(server));
        var changed = false;
        for (final var period : used(config)) {
            final var outcome = PERIODS.endIfDue(
                server, period.id(), period.schedule(), clock, stats, ended ->
                    end(server, config, period, ended.missedWholePeriod(), stats.get())
            );
            changed |= outcome != StatPeriods.Outcome.UNCHANGED;
        }

        if (changed) {
            Leaders.refresh(server, config, config.categories(), stats.get());
        }
    }

    /**
     * Forgets periods that aren't in the config any more, or that no category uses, so their
     * snapshots can be deleted, and warns about each one.
     */
    public static void forgetRemoved(MinecraftServer server, LeadersConfig config) {
        final var ids = used(config).stream().map(Period::id).toList();
        PERIODS.forgetExcept(server, ids).forEach(id -> LOGGER.warn(
            "Period '{}' isn't in the config, or no category uses it, so its snapshot will be released",
            id
        ));
    }

    // The periods at least one category uses
    private static List<Period> used(LeadersConfig config) {
        return config.periods().stream().filter(period -> !config.categoriesIn(period.id()).isEmpty()).toList();
    }

    // Ranks the period's categories once more from the stats as it ends, saves their final results,
    // fires the event, and announces the winners, unless they're stale
    private static void end(
        MinecraftServer server,
        LeadersConfig config,
        Period period,
        boolean stale,
        Map<UUID, Map<String, Integer>> stats
    ) {
        Leaders.refresh(server, config, config.categoriesIn(period.id()), stats);
        final var winners = Leaders.saveFinalResults(server, config, period.id());
        final var end = new LeaderEvents.PeriodEnd(
            period.id(),
            period.displayTitle(),
            winners,
            !winners.isEmpty() && !stale
        );

        LeaderEvents.PERIOD_ENDED.invoker().onPeriodEnded(server, end);
        LeaderAnnouncements.announcePeriod(server, config, end);
    }
}
