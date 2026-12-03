package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.digest.Archive;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.IssueSummary;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.text.ReadableColours;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.List;
import java.util.Optional;

import static dev.seeruk.bundle.digest.SeersDigest.LOGGER;

/**
 * Issues' books, and copies of them. An issue's book is laid out once, when it's published, so
 * every copy of it is the same, however long after it's made.
 */
public final class DigestBooks {
    // Vanilla's generation for a copy of a copy, which can't be copied again
    private static final int COPY_OF_COPY = 2;

    // How many times `warmUp` lays out its sample. Java only optimizes code that's run often, and
    // the first layouts take many times longer than later ones.
    private static final int WARM_UP_RUNS = 100;

    // Where a light book keeps the number of the issue it's a copy of
    private static final String ISSUE = SeersDigest.MOD_ID + ":issue";

    private DigestBooks() {}

    /**
     * A copy of the issue's book as it was published, if it's been saved.
     */
    public static Optional<ItemStack> copy(MinecraftServer server, int number) {
        return Archive.book(server, number).map(DigestBooks::stack);
    }

    /**
     * The issue's book as it's published: compared with the one before it in the archive, with
     * players and advancements shown as they are now, and colours too light for the page darkened.
     * It's titled with the issue's number, e.g. "Seer's Digest #12", and is a copy of a copy, so it
     * can't be copied again. Warns if it's too long to fit, so some of its sections are left out,
     * or if a section's title or {@code more} entry doesn't fit in its {@code maxPages}.
     */
    public static WrittenBookContent layOutForPublishing(
        MinecraftServer server,
        DigestConfig config,
        BookConfig book,
        Issue issue
    ) {
        final var laidOut = layOut(server, config, book, issue);
        warnIfTooLong(issue, laidOut);
        warnIfCutToFit(issue, laidOut);
        return content(issue, pages(laidOut));
    }

    /**
     * A copy of the issue's book as it would be published now (see {@link #layOutForPublishing}),
     * e.g. for an issue that hasn't been published yet.
     */
    public static ItemStack preview(MinecraftServer server, DigestConfig config, BookConfig book, Issue issue) {
        return stack(content(issue, pages(layOut(server, config, book, issue))));
    }

    /**
     * Lays out a sample issue's book {@code WARM_UP_RUNS} times and throws it away, so the code
     * that lays out books is loaded and optimized before the first issue is published, rather than
     * while it's being published.
     */
    public static void warmUp(DigestConfig config, BookConfig book) {
        final var previous = BookChecks.sample(1, 1, config);
        final var issue = BookChecks.sample(2, 2, config);
        for (var run = 0; run < WARM_UP_RUNS; run++) {
            pages(BookLayout.layOut(BookWriter.write(issue, Optional.of(previous), config, book, BookChecks.LOOKUPS)));
        }
    }

    /**
     * A written book with the book's title and author, but no pages.
     */
    public static ItemStack blank(BookConfig book) {
        return stack(content(book.title(), book.author(), List.of()));
    }

    /**
     * A copy of the issue without its pages, so it's small, but with its number (see
     * {@link #issueOf}).
     */
    public static ItemStack light(IssueSummary issue) {
        final var stack = stack(content(numbered(issue.title(), issue.number()), issue.author(), List.of()));
        final var data = new CompoundTag();
        data.putInt(ISSUE, issue.number());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        return stack;
    }

    /**
     * The number of the issue a light book (see {@link #light}) is a copy of, if it is one.
     */
    public static Optional<Integer> issueOf(ItemStack stack) {
        final var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return Optional.empty();
        }
        return data.copyTag().getInt(ISSUE);
    }

    // The laid-out pages, with colours too light for the page darkened
    private static List<Component> pages(BookLayout.LaidOut laidOut) {
        return laidOut.pages().stream()
            .map(page -> ReadableColours.onLight(ReadableColours.BOOK_PAGE, page))
            .toList();
    }

    // The issue's book with the given pages, titled with its number
    private static WrittenBookContent content(Issue issue, List<Component> pages) {
        return content(numbered(issue.title(), issue.number()), issue.author(), pages);
    }

    // An issue's title with its number, e.g. "Seer's Digest #12"
    private static String numbered(String title, int number) {
        return title + " #" + number;
    }

    private static WrittenBookContent content(String title, String author, List<Component> pages) {
        return new WrittenBookContent(
            Filterable.passThrough(title),
            author,
            COPY_OF_COPY,
            pages.stream().map(Filterable::passThrough).toList(),
            true
        );
    }

    private static ItemStack stack(WrittenBookContent content) {
        final var stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, content);
        return stack;
    }

    private static void warnIfTooLong(Issue issue, BookLayout.LaidOut laidOut) {
        if (!laidOut.leftOut().isEmpty()) {
            LOGGER.warn(
                "Issue #{} is too long for one book, so its last {} sections are left out. Lower other sections' max_pages in {}.yml to make room for them",
                issue.number(),
                laidOut.leftOut().size(),
                BookConfig.FILE
            );
        }
    }

    private static void warnIfCutToFit(Issue issue, BookLayout.LaidOut laidOut) {
        for (final var adjusted : laidOut.adjustments()) {
            final var problem = switch (adjusted.adjustment()) {
                case TITLE_TOO_LONG -> "has a title too long for its max_pages, so it's left out";
                case MORE_CUT_SHORT -> "has a more entry too long for its max_pages, so it's cut short or left out";
            };
            LOGGER.warn(
                "Issue #{}'s section '{}' {}. Raise its max_pages in {}.yml to make room",
                issue.number(),
                adjusted.section().id(),
                problem,
                BookConfig.FILE
            );
        }
    }

    private static BookLayout.LaidOut layOut(MinecraftServer server, DigestConfig config, BookConfig book, Issue issue) {
        final var previous = Archive.get(server, issue.number() - 1);
        return BookLayout.layOut(BookWriter.write(issue, previous, config, book, Lookups.of(server, book.nameHover())));
    }
}
