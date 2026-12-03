package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.storage.KeyedWorldStorage;
import dev.seeruk.bundle.core.storage.WorldStorage;
import dev.seeruk.bundle.digest.api.Issue;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.component.WrittenBookContent;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static dev.seeruk.bundle.digest.SeersDigest.LOGGER;
import static dev.seeruk.bundle.digest.SeersDigest.MOD_ID;

/**
 * Every issue that's been published, with its book as it was published, kept forever, so any can
 * be read again.
 */
public final class Archive {
    // What's shown about each issue, oldest first, so issues can be listed and counted without
    // loading every one
    private static final WorldStorage<List<IssueSummary>> SUMMARIES = WorldStorage.create(
        MOD_ID, "issue_summaries", IssueSummary.CODEC.listOf(), List::of
    );

    // Each issue, by its number, each in its own file, so publishing one doesn't save the others
    // again
    private static final KeyedWorldStorage<Issue> ISSUES = KeyedWorldStorage.create(
        MOD_ID, "issues", Issue.CODEC
    );

    // Each issue's book, by its number, each in its own file, for the same reason
    private static final KeyedWorldStorage<WrittenBookContent> BOOKS = KeyedWorldStorage.create(
        MOD_ID, "books", WrittenBookContent.CODEC
    );

    private Archive() {}

    /**
     * What's shown about every issue, oldest first.
     */
    public static List<IssueSummary> summaries(MinecraftServer server) {
        return SUMMARIES.get(server);
    }

    /**
     * What's shown about the latest issue, if any have been published.
     */
    public static Optional<IssueSummary> latest(MinecraftServer server) {
        final var summaries = summaries(server);
        return summaries.isEmpty() ? Optional.empty() : Optional.of(summaries.getLast());
    }

    public static Optional<Issue> get(MinecraftServer server, int number) {
        return ISSUES.get(server, key(number));
    }

    /**
     * Whether the numbered issue has been published, without loading it.
     */
    public static boolean exists(MinecraftServer server, int number) {
        return ISSUES.exists(server, key(number));
    }

    /**
     * The issue's book, as it was published, if it's been published.
     */
    public static Optional<WrittenBookContent> book(MinecraftServer server, int number) {
        return BOOKS.get(server, key(number));
    }

    /**
     * The number the next issue should have: one more than the latest issue, counting saved issues
     * missing from the summaries, so none of them is ever replaced.
     */
    public static int nextIssueNumber(MinecraftServer server) {
        final var listed = latest(server).map(IssueSummary::number).orElse(0);
        final var saved = savedNumbers(server).stream().max(Integer::compare).orElse(0);
        return Math.max(listed, saved) + 1;
    }

    /**
     * Adds the issue to the archive, with its book as it's published.
     */
    public static void add(MinecraftServer server, Issue issue, WrittenBookContent book) {
        ISSUES.set(server, key(issue.number()), issue);
        BOOKS.set(server, key(issue.number()), book);
        SUMMARIES.update(server, summaries -> {
            final var updated = new ArrayList<>(summaries);
            updated.add(IssueSummary.of(issue));
            return List.copyOf(updated);
        });
    }

    /**
     * Adds a summary for each saved issue the summaries are missing, e.g. because the server crashed
     * while saving them, or their file couldn't be read. An issue that can't be read is logged and
     * left out, and its files are kept, so it can be recovered by hand.
     */
    public static void addMissingSummaries(MinecraftServer server) {
        final var listed = summaries(server).stream().map(IssueSummary::number).collect(Collectors.toSet());
        final var found = new ArrayList<IssueSummary>();
        for (final var number : savedNumbers(server)) {
            if (listed.contains(number)) {
                continue;
            }

            final var issue = get(server, number);
            if (issue.isEmpty()) {
                LOGGER.error("Couldn't read issue #{}, so it's left out of the list of issues", number);
                continue;
            }
            found.add(IssueSummary.of(issue.get()));
        }
        if (found.isEmpty()) {
            return;
        }

        SUMMARIES.update(server, summaries -> Stream.concat(summaries.stream(), found.stream())
            .sorted(Comparator.comparingInt(IssueSummary::number))
            .toList());
    }

    /**
     * Saves a book from {@code books} for each issue without one, e.g. because the server stopped
     * before it was saved.
     */
    public static void addMissingBooks(MinecraftServer server, Function<Issue, WrittenBookContent> books) {
        summaries(server).stream()
            .map(IssueSummary::number)
            .filter(number -> !BOOKS.exists(server, key(number)))
            .flatMap(number -> get(server, number).stream())
            .forEach(issue -> BOOKS.set(server, key(issue.number()), books.apply(issue)));
    }

    /**
     * Forgets the issue's summary, as if the server crashed while saving it. Only tests use this, as
     * nothing else removes a summary, so they can check what happens when one's missing.
     */
    static void forgetSummary(MinecraftServer server, int number) {
        SUMMARIES.update(server, summaries -> summaries.stream()
            .filter(summary -> summary.number() != number)
            .toList());
    }

    /**
     * Forgets the issue's book, as if the server stopped before it was saved. Only tests use this,
     * as nothing else removes a book, so they can check what happens when one's missing.
     */
    static void forgetBook(MinecraftServer server, int number) {
        BOOKS.remove(server, key(number));
    }

    // The numbers of the issues with a saved file, or none if they can't be listed, which is logged.
    // Other files in their folder (e.g. a backup) are left out.
    private static Set<Integer> savedNumbers(MinecraftServer server) {
        try {
            return ISSUES.savedKeys(server).stream()
                .flatMap(key -> number(key).stream())
                .collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            LOGGER.warn("Couldn't list the saved issues, so only those in the list of issues are counted", e);
            return Set.of();
        }
    }

    private static String key(int number) {
        return Integer.toString(number);
    }

    // The issue number the key is for, if it's one `key` could have written
    private static Optional<Integer> number(String key) {
        try {
            final var number = Integer.parseInt(key);
            return key(number).equals(key) ? Optional.of(number) : Optional.empty();
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
