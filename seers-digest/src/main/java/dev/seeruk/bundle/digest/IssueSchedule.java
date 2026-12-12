package dev.seeruk.bundle.digest;

import com.google.common.base.Suppliers;
import dev.seeruk.bundle.core.api.StatEvents.StatReset;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.stats.StatPeriods;
import dev.seeruk.bundle.digest.api.DigestEvents;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.book.BookConfig;
import dev.seeruk.bundle.digest.book.DigestBooks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.component.WrittenBookContent;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dev.seeruk.bundle.digest.SeersDigest.MOD_ID;

/**
 * The schedule issues are published on. Each issue covers everything since the one before it,
 * kept as a period (see {@link StatPeriods}) that ends when the issue is published. Issues are
 * published under the book's title and author.
 */
public final class IssueSchedule {
    // The period the current issue covers
    static final String ISSUE = "issue";

    private static final StatPeriods PERIODS = StatPeriods.of(MOD_ID);

    private final DigestConfig config;
    private final BookConfig book;
    private final BiFunction<MinecraftServer, Issue, WrittenBookContent> books;
    private final String period;
    private final Clock clock;

    // A way of ending the issue's period (e.g. `StatPeriods.endIfDue`), given the stats the next
    // period starts from, and what to do as the period ends
    @FunctionalInterface
    private interface PeriodEnding {
        StatPeriods.Outcome end(
            Supplier<Map<UUID, Map<String, Integer>>> stats,
            Consumer<StatPeriods.Ended> ending
        );
    }

    /**
     * A schedule covering any period, with any books. Tests use their own period and books, so
     * they don't affect the current issue, or lay out real books.
     *
     * @param config The digest's config.
     * @param book   The book's config.
     * @param books  Gives each issue's book as it's published.
     * @param period The period issues cover.
     * @param clock  Says what time it is, in the schedule's time zone.
     */
    IssueSchedule(
        DigestConfig config,
        BookConfig book,
        BiFunction<MinecraftServer, Issue, WrittenBookContent> books,
        String period,
        Clock clock
    ) {
        this.config = config;
        this.book = book;
        this.books = books;
        this.period = period;
        this.clock = clock;
    }

    /**
     * The digest's schedule, covering the current issue, with each issue's book laid out from the
     * config as it's published.
     */
    public static IssueSchedule of(DigestConfig config, BookConfig book, Clock clock) {
        return new IssueSchedule(
            config,
            book,
            (server, issue) -> DigestBooks.layOutForPublishing(server, config, book, issue),
            ISSUE,
            clock
        );
    }

    /**
     * Forgets periods other than the current issue's, e.g. ones tests used, so their snapshots can
     * be deleted.
     */
    public static void forgetOldPeriods(MinecraftServer server) {
        PERIODS.forgetExcept(server, List.of(ISSUE));
    }

    /**
     * Publishes the issue if the schedule has come round since it started (see
     * {@link StatPeriods#endIfDue}). Every issue, the first included, starts with no moments, as it
     * only counts what happens from when it starts. {@link DigestEvents#PUBLISHED} is fired once
     * the next issue has started.
     */
    public void publishIfDue(MinecraftServer server) {
        publish(server, (stats, ending) -> PERIODS.endIfDue(
            server, period, config.schedule(), clock, stats, ending
        ));
    }

    /**
     * Saves what the stats being reset have counted in the issue, if any group counts them, so
     * the issue keeps what they counted (see {@link StatPeriods#recordResets}).
     */
    public void recordResets(MinecraftServer server, Map<UUID, Map<String, StatReset>> resetting) {
        PERIODS.recordResets(server, resetting, config::counts);
    }

    /**
     * Publishes the issue now, rather than when the schedule says, if anyone's been active since
     * the last one. The next issue then covers from now, starting with no moments.
     * {@link DigestEvents#PUBLISHED} is fired once the next issue has started.
     */
    public Optional<Issue> publishNow(MinecraftServer server) {
        return publish(server, (stats, ending) -> PERIODS.endNow(
            server, period, config.schedule(), clock, stats, ending
        ));
    }

    /**
     * Lays out and saves a book for each published issue without one, e.g. because the server
     * stopped before it was saved (see {@link Archive#addMissingBooks}).
     */
    public void layOutMissingBooks(MinecraftServer server) {
        Archive.addMissingBooks(server, issue -> books.apply(server, issue));
    }

    /**
     * The issue as it would be if it were published now, without publishing it, if it has started
     * and anyone's been active since the last one.
     */
    public Optional<Issue> upcoming(MinecraftServer server) {
        final var now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        return PERIODS.started(server, period)
            .flatMap(started -> build(server, started, now, AllPlayerStats.read(server)));
    }

    // A new issue has started if the last ended, or if it started without one before it. Either
    // way, it only counts stats from now, so it only has moments from now too.
    private static void forgetMomentsIfStarted(MinecraftServer server, StatPeriods.Outcome outcome) {
        if (outcome != StatPeriods.Outcome.UNCHANGED) {
            Moments.forget(server);
        }
    }

    // An issue, and the book it's laid out in
    private record Publication(Issue issue, WrittenBookContent book) {}

    // Builds the issue while the period's snapshot and moments still stand for when it started, and
    // only archives it once the next issue has started, so it's never archived for a period that
    // didn't end. `DigestEvents.PUBLISHED` is fired last, so a listener that fails can't leave the
    // period to end again, publishing the issue twice.
    private Optional<Issue> publish(MinecraftServer server, PeriodEnding ending) {
        final var stats = Suppliers.memoize(() -> AllPlayerStats.read(server));
        final var prepared = new AtomicReference<Optional<Publication>>(Optional.empty());
        final var outcome = ending.end(stats, ended -> prepared.set(prepare(server, ended, stats.get())));

        final var publication = prepared.get();
        publication.ifPresent(found -> Archive.add(server, found.issue(), found.book()));
        forgetMomentsIfStarted(server, outcome);

        final var issue = publication.map(Publication::issue);
        issue.ifPresent(published -> DigestEvents.PUBLISHED.invoker().onPublished(server, published));
        return issue;
    }

    // The issue the period covers, laid out in its book, unless nobody was active
    private Optional<Publication> prepare(
        MinecraftServer server,
        StatPeriods.Ended ended,
        Map<UUID, Map<String, Integer>> stats
    ) {
        return build(server, ended.started(), ended.ended(), stats)
            .map(issue -> new Publication(issue, books.apply(server, issue)));
    }

    // The issue covering the period from `started` to `ended`, numbered after the latest, from
    // players' stats as they are at `ended`, unless nobody was active. The config's
    // `excludedPlayers` are left out.
    private Optional<Issue> build(
        MinecraftServer server,
        Instant started,
        Instant ended,
        Map<UUID, Map<String, Integer>> stats
    ) {
        final var excluded = config.excludedPlayers();
        return Issues.build(
            Archive.nextIssueNumber(server),
            book.title(),
            book.author(),
            started,
            ended,
            config.groups(),
            excluded.leaveOutOf(server, PERIODS.sinceStart(server, period, stats)),
            PERIODS.playersAtStart(server, period),
            Moments.pending(server).without(player -> excluded.matches(server, player))
        );
    }
}
