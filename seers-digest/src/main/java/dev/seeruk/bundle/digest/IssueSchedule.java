package dev.seeruk.bundle.digest;

import com.google.common.base.Suppliers;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.stats.StatPeriods;
import dev.seeruk.bundle.digest.api.DigestEvents;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.book.BookConfig;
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
import java.util.function.Function;

import static dev.seeruk.bundle.digest.SeersDigest.MOD_ID;

/**
 * The schedule issues are published on. Each issue covers everything since the one before it,
 * kept as a period (see {@link StatPeriods}) that ends when the issue is published.
 */
public final class IssueSchedule {
    // The period the current issue covers. Tests use their own, so they don't affect it.
    static final String ISSUE = "issue";

    private static final StatPeriods PERIODS = StatPeriods.of(MOD_ID);

    private IssueSchedule() {}

    /**
     * Forgets periods other than the current issue's, e.g. ones tests used, so their snapshots can
     * be deleted.
     */
    public static void forgetOldPeriods(MinecraftServer server) {
        PERIODS.forgetExcept(server, List.of(ISSUE));
    }

    /**
     * Publishes the current issue if the schedule has come round since it started (see
     * {@link StatPeriods#endIfDue}), under the book's title and author, with its book from
     * {@code books}. Every issue, the first included, starts with no moments, as it only counts
     * what happens from when it starts.
     */
    public static void publishIfDue(
        MinecraftServer server,
        DigestConfig config,
        BookConfig book,
        Function<Issue, WrittenBookContent> books,
        Clock clock
    ) {
        publishIfDue(server, config, book, books, ISSUE, clock);
    }

    /**
     * Publishes the current issue now, rather than when the schedule says, under the book's title
     * and author, with its book from {@code books}, if anyone's been active since the last one. The
     * next issue then covers from now, starting with no moments.
     */
    public static Optional<Issue> publishNow(
        MinecraftServer server,
        DigestConfig config,
        BookConfig book,
        Function<Issue, WrittenBookContent> books,
        Clock clock
    ) {
        return publishNow(server, config, book, books, ISSUE, clock);
    }

    /**
     * The current issue as it would be if it were published now, under the book's title and author,
     * without publishing it, if the current issue has started and anyone's been active since the
     * last one.
     */
    public static Optional<Issue> upcoming(MinecraftServer server, DigestConfig config, BookConfig book, Clock clock) {
        final var now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        return PERIODS.started(server, ISSUE)
            .flatMap(started -> build(server, config, book, ISSUE, started, now, AllPlayerStats.read(server)));
    }

    static StatPeriods.Outcome publishIfDue(
        MinecraftServer server,
        DigestConfig config,
        BookConfig book,
        Function<Issue, WrittenBookContent> books,
        String period,
        Clock clock
    ) {
        // Read once, only if the issue starts or ends, and shared with the issue it ends with
        final var stats = Suppliers.memoize(() -> AllPlayerStats.read(server));
        final var outcome = PERIODS.endIfDue(
            server, period, config.schedule(), clock, stats, ended ->
                publish(server, config, book, books, period, ended, stats.get())
        );
        forgetMomentsIfStarted(server, outcome);
        return outcome;
    }

    static Optional<Issue> publishNow(
        MinecraftServer server,
        DigestConfig config,
        BookConfig book,
        Function<Issue, WrittenBookContent> books,
        String period,
        Clock clock
    ) {
        // The issue is made while the period ends, before the next starts, as that's when its stats
        // can still be counted (see StatPeriods#endNow). It's kept here to be returned afterwards.
        final var published = new AtomicReference<Issue>();
        final var stats = Suppliers.memoize(() -> AllPlayerStats.read(server));
        final var outcome = PERIODS.endNow(
            server, period, config.schedule(), clock, stats, ended ->
                publish(server, config, book, books, period, ended, stats.get()).ifPresent(published::set)
        );
        forgetMomentsIfStarted(server, outcome);
        return Optional.ofNullable(published.get());
    }

    // A new issue has started if the last ended, or if it started without one before it. Either
    // way, it only counts stats from now, so it only has moments from now too.
    private static void forgetMomentsIfStarted(MinecraftServer server, StatPeriods.Outcome outcome) {
        if (outcome != StatPeriods.Outcome.UNCHANGED) {
            Moments.forget(server);
        }
    }

    // Makes the issue, then archives it with its book and fires the event, unless nobody was active
    private static Optional<Issue> publish(
        MinecraftServer server,
        DigestConfig config,
        BookConfig book,
        Function<Issue, WrittenBookContent> books,
        String period,
        StatPeriods.Ended ended,
        Map<UUID, Map<String, Integer>> stats
    ) {
        final var issue = build(server, config, book, period, ended.started(), ended.ended(), stats);
        issue.ifPresent(found -> {
            Archive.add(server, found, books.apply(found));
            DigestEvents.PUBLISHED.invoker().onPublished(server, found);
        });
        return issue;
    }

    // The issue covering the period from `started` to `ended`, numbered after the latest, from
    // players' stats as they are at `ended`, unless nobody was active
    private static Optional<Issue> build(
        MinecraftServer server,
        DigestConfig config,
        BookConfig book,
        String period,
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
