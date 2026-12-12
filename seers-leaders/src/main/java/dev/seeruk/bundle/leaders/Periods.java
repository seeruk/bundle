package dev.seeruk.bundle.leaders;

import com.google.common.base.Suppliers;
import dev.seeruk.bundle.core.api.StatEvents.StatReset;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.stats.StatPeriods;
import dev.seeruk.bundle.leaders.LeadersConfig.Category;
import dev.seeruk.bundle.leaders.LeadersConfig.Period;
import dev.seeruk.bundle.leaders.api.LeaderEvents;
import net.minecraft.server.MinecraftServer;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static dev.seeruk.bundle.leaders.SeersLeaders.LOGGER;
import static dev.seeruk.bundle.leaders.SeersLeaders.MOD_ID;

/**
 * Periods (see {@link Period}): the stretches of time that periodic categories count stats in.
 */
public final class Periods {
    private static final StatPeriods PERIODS = StatPeriods.of(MOD_ID);

    private Periods() {}

    /**
     * Each player's stats when the period started, if it has.
     */
    public static Optional<Map<UUID, Map<String, Integer>>> atStart(MinecraftServer server, String period) {
        return PERIODS.atStart(server, period);
    }

    /**
     * The stats that have been reset in the period, with what each counts on top of its
     * value (see {@link StatPeriods#resets}).
     */
    public static Map<UUID, Map<String, Long>> resets(MinecraftServer server, String period) {
        return PERIODS.resets(server, period);
    }

    /**
     * Saves what the counted stats being reset have counted in each period, so the periods keep
     * what they counted (see {@link StatPeriods#recordResets}).
     *
     * @param server    The server.
     * @param resetting Each player's stats being reset, by UUID, with values before and after.
     * @param counted   Which stats the periods' categories count, by name.
     */
    public static void recordResets(
        MinecraftServer server,
        Map<UUID, Map<String, StatReset>> resetting,
        Predicate<String> counted
    ) {
        PERIODS.recordResets(server, resetting, counted);
    }

    /**
     * Ends any period a category uses whose schedule has come round since it started, saving its
     * results, and starts the next (see {@link StatPeriods#endIfDue}). If any started or ended,
     * every category is ranked again, then {@link LeaderEvents#CHANGED} and
     * {@link LeaderEvents#PERIOD_ENDED} are fired, the changes and winners are announced, and this
     * returns true. If a period fails to end, those that already ended are still ranked again and
     * announced before the failure is thrown. Periods no category uses aren't kept track of, as
     * they'd never have results.
     */
    public static boolean endIfDue(MinecraftServer server, LeadersConfig config, Clock clock) {
        // Read once, only if a period starts or ends, and shared by every period and the ranking
        final var stats = Suppliers.memoize(() -> AllPlayerStats.read(server));
        final var ends = new ArrayList<PeriodResult>();
        var changed = false;
        try {
            for (final var period : used(config)) {
                final var outcome = endPeriodIfDue(server, config, period, clock, stats, ends::add);
                changed |= outcome != StatPeriods.Outcome.UNCHANGED;
            }
        } finally {
            if (changed) {
                refreshAndAnnounce(server, config, stats.get(), ends);
            }
        }
        return changed;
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

    // A period's categories, ranked as it ended, and whether its winners are stale
    private record Ending(Leaders.Ranking ranking, boolean stale) {}

    // How a period ended, and the changes of leader its final ranking made
    private record PeriodResult(LeaderEvents.PeriodEnd end, List<LeaderEvents.Change> changes) {}

    // Ends the period if it's due, saving its final results, and gives how it ended to `ended`
    private static StatPeriods.Outcome endPeriodIfDue(
        MinecraftServer server,
        LeadersConfig config,
        Period period,
        Clock clock,
        Supplier<Map<UUID, Map<String, Integer>>> stats,
        Consumer<PeriodResult> ended
    ) {
        final var categories = config.categoriesIn(period.id());
        // Ranked while the period's snapshot still stands for when it started, so the final
        // results count the whole period
        final var ending = new AtomicReference<Ending>();
        final var outcome = PERIODS.endIfDue(server, period.id(), period.schedule(), clock, stats, end -> {
            final var ranking = Leaders.rank(server, categories, config.excludedPlayers(), stats.get());
            ending.set(new Ending(ranking, end.missedWholePeriod()));
        });
        if (outcome == StatPeriods.Outcome.ENDED) {
            ended.accept(saveFinalResults(server, period, categories, ending.get()));
        }
        return outcome;
    }

    // Saves the period's final ranking and results, returning how it ended. Its winners are only
    // announceable if there are any, and they aren't stale.
    private static PeriodResult saveFinalResults(
        MinecraftServer server,
        Period period,
        List<Category> categories,
        Ending ending
    ) {
        Leaders.saveRanking(server, ending.ranking());
        final var winners = Leaders.saveFinalResults(server, categories, ending.ranking().boards());
        final var end = new LeaderEvents.PeriodEnd(
            period.id(),
            period.displayTitle(),
            winners,
            !winners.isEmpty() && !ending.stale()
        );
        return new PeriodResult(end, ending.ranking().changes());
    }

    // Ranks every category again, now the next periods have started, then fires the events and
    // announces them in the order they happened: each period's last changes of leader, its end,
    // then the changes since the next periods started
    private static void refreshAndAnnounce(
        MinecraftServer server,
        LeadersConfig config,
        Map<UUID, Map<String, Integer>> stats,
        List<PeriodResult> ends
    ) {
        final var current = Leaders.rank(server, config.categories(), config.excludedPlayers(), stats);
        Leaders.saveRanking(server, current);
        LeaderMannequins.showAll(config);

        ends.forEach(result -> Leaders.notifyChanges(server, config.announcement(), result.changes()));
        for (final var result : ends) {
            LeaderEvents.PERIOD_ENDED.invoker().onPeriodEnded(server, result.end());
            LeaderAnnouncements.announcePeriod(server, config.periodAnnouncement(), result.end());
        }
        Leaders.notifyChanges(server, config.announcement(), current.changes());
    }
}
