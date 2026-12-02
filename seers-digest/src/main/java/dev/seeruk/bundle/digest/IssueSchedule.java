package dev.seeruk.bundle.digest;

import com.google.common.base.Suppliers;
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

    // Ends the period with `ending`, publishing the issue it covers, unless nobody was active.
    // Publishing happens in this order:
    // 1. Players' stats are read, once, only if the period starts or ends.
    // 2. The period ends, and the issue is archived while the period's snapshot still stands for
    //    when it started, so the issue counts the stats since then, and the moments pending since
    //    then (see `archive`).
    // 3. The next period starts from the same stats read in 1, so nothing's counted twice or
    //    missed out.
    // 4. The pending moments are forgotten (see `forgetMomentsIfStarted`), so the next issue
    //    starts with none.
    // 5. `DigestEvents.PUBLISHED` is fired, once the next issue has started, so a listener that
    //    fails can't leave the period to end again, publishing the issue twice.
    private Optional<Issue> publish(MinecraftServer server, PeriodEnding ending) {
        final var stats = Suppliers.memoize(() -> AllPlayerStats.read(server));
        // The issue's archived while the period ends, so it's kept here to be published afterwards
        final var archived = new AtomicReference<Issue>();
        final var outcome = ending.end(stats, ended -> {
            final var issue = archive(server, ended, stats.get());
            issue.ifPresent(archived::set);
        });
        forgetMomentsIfStarted(server, outcome);

        final var issue = Optional.ofNullable(archived.get());
        issue.ifPresent(published -> DigestEvents.PUBLISHED.invoker().onPublished(server, published));
        return issue;
    }

    // Makes the issue the period covers, and archives it with its book, unless nobody was active
    private Optional<Issue> archive(
        MinecraftServer server,
        StatPeriods.Ended ended,
        Map<UUID, Map<String, Integer>> stats
    ) {
        final var issue = build(server, ended.started(), ended.ended(), stats);
        issue.ifPresent(found -> Archive.add(server, found, books.apply(server, found)));
        return issue;
    }

    // The issue covering the period from `started` to `ended`, numbered after the latest, from
    // players' stats as they are at `ended`, unless nobody was active
    private Optional<Issue> build(
        MinecraftServer server,
        Instant started,
        Instant ended,
        Map<UUID, Map<String, Integer>> stats
    ) {
        return Issues.build(
            Archive.nextIssueNumber(server),
            book.title(),
            book.author(),
            started,
            ended,
            config.groups(),
            PERIODS.sinceStart(server, period, stats),
            PERIODS.playersAtStart(server, period),
            Moments.pending(server)
        );
    }
}
