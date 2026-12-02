package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.storage.KeyedWorldStorage;
import dev.seeruk.bundle.core.storage.WorldStorage;
import dev.seeruk.bundle.digest.api.Issue;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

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
     * The number the next issue should have.
     */
    public static int nextIssueNumber(MinecraftServer server) {
        final var summaries = summaries(server);
        return summaries.isEmpty() ? 1 : summaries.getLast().number() + 1;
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
     * Forgets the issue's book, as if the server stopped before it was saved. Only tests use this,
     * as nothing else removes a book, so they can check what happens when one's missing.
     */
    static void forgetBook(MinecraftServer server, int number) {
        BOOKS.remove(server, key(number));
    }

    private static String key(int number) {
        return Integer.toString(number);
    }
}
