package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.text.TextComponents;
import dev.seeruk.bundle.text.TextWidths;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;

/**
 * Lays out a book's pages: a cover, a contents page linking to each section, then each section
 * starting on a new page. Lines are fitted to Vanilla's book pages, measured as the client's
 * default font would show them (see {@code TextWidths}).
 */
public final class BookLayout {
    /** The most pages a Vanilla book can have. */
    public static final int MAX_PAGES = 100;

    static final int PAGE_WIDTH = 114;
    // Pages show 14 lines, but one is left spare, so a line the client wraps once more than
    // expected (e.g. with a resource pack's wider font) moves into it rather than off the page
    static final int PAGE_LINES = 13;

    // While sections are being left out, contents entries are measured with the widest page
    // number a book can have, so the contents take at least as many pages as they'll need
    private static final int WIDEST_PAGE = MAX_PAGES;

    // The most lines a title takes on each page its section carries on to, so those pages always
    // have room for what carries on
    private static final int MAX_HEADING_LINES = 3;

    // Ends text that's been cut short to fit
    private static final String CUT = "...";

    private BookLayout() {}

    /**
     * A laid out book.
     *
     * @param pages   Every page, in order.
     * @param leftOut Sections that didn't fit within {@link #MAX_PAGES}, which were left out.
     */
    public record LaidOut(List<Component> pages, List<BookSection> leftOut) {}

    /**
     * The words the layout adds to a book, around what its sections say.
     *
     * @param contents  The contents page's title.
     * @param continued Added to a title on each page its section carries on to, in the title's
     *                  style, e.g. " (cont.)".
     * @param entry     A contents entry, given a section's title and the page it starts on.
     * @param goTo      A contents entry's tooltip, given the page it goes to.
     */
    public record Wording(
        Component contents,
        String continued,
        BiFunction<Component, Integer, Component> entry,
        IntFunction<Component> goTo
    ) {}

    /**
     * Lays out the cover, the contents, and the sections. The cover is always one page, cut short
     * if it's too long. Sections are left out from the end, whole, until the book fits within
     * {@link #MAX_PAGES}.
     */
    public static LaidOut layOut(WrittenBook book) {
        final var sections = book.sections();
        final var wording = book.wording();
        final var sectionPages = sections.stream().map(section -> pagesOf(section, wording)).toList();
        var kept = sections.size();
        var contentsPages = contents(sections, List.of(), wording).size();

        while (kept > 0 && 1 + contentsPages + pageCount(sectionPages.subList(0, kept)) > MAX_PAGES) {
            kept--;
            contentsPages = contents(sections.subList(0, kept), List.of(), wording).size();
        }

        // Real page numbers are never wider than the widest, so the contents can only take the
        // same number of pages with them, or fewer. Fewer moves every section forward, which can
        // only make the numbers narrower again, so this is repeated until the contents stop
        // shrinking, when their page numbers are right.
        final var keptSections = sections.subList(0, kept);
        final var keptPages = sectionPages.subList(0, kept);
        var contents = contents(keptSections, starts(keptPages, contentsPages), wording);
        while (contents.size() < contentsPages) {
            contentsPages = contents.size();
            contents = contents(keptSections, starts(keptPages, contentsPages), wording);
        }

        final var pages = new ArrayList<List<Component>>();
        pages.add(lines(book.cover()).stream()
            .map(line -> book.centredCover() ? TextComponents.centre(line, PAGE_WIDTH) : line)
            .limit(PAGE_LINES)
            .toList());
        pages.addAll(contents);
        keptPages.forEach(pages::addAll);

        return new LaidOut(
            pages.stream().map(BookLayout::join).toList(),
            List.copyOf(sections.subList(kept, sections.size()))
        );
    }

    // The page each section starts on, after the cover, the contents, and every section before it
    private static List<Integer> starts(List<List<List<Component>>> sectionPages, int contentsPages) {
        final var starts = new ArrayList<Integer>();
        var next = 2 + contentsPages;
        for (final var pages : sectionPages) {
            starts.add(next);
            next += pages.size();
        }
        return starts;
    }

    // The section's pages, with as many of its entries as fit in its `maxPages`, then its `more`
    // entry for the rest
    private static List<List<Component>> pagesOf(BookSection section, Wording wording) {
        final var entries = section.entries().size();
        if (section.maxPages() == 0) {
            return Wrapped.of(section, wording, entries).pagesWithFirstNEntries(entries);
        }

        // Every entry takes at least a line, so no more entries than its pages have lines can fit,
        // and the rest don't need wrapping
        final var wrapped = Wrapped.of(section, wording, Math.min(entries, section.maxPages() * PAGE_LINES));
        final var kept = largestThatFits(
            wrapped.entries().size(),
            n -> wrapped.pagesWithFirstNEntries(n).size() <= section.maxPages()
        );
        return wrapped.pagesWithFirstNEntries(kept);
    }

    // The largest count from 0 to `max` that fits, e.g. how many entries or characters can be kept.
    // Keeping fewer never takes more room, and keeping none is taken to fit, so it's found by a
    // binary search.
    private static int largestThatFits(int max, IntPredicate fits) {
        if (fits.test(max)) {
            return max;
        }

        var fitting = 0;
        var tooMany = max;
        while (tooMany - fitting > 1) {
            final var middle = (fitting + tooMany) / 2;
            if (fits.test(middle)) {
                fitting = middle;
            } else {
                tooMany = middle;
            }
        }
        return fitting;
    }

    /**
     * A section wrapped into lines once, so it can be laid out with any number of its wrapped
     * entries without wrapping it again.
     *
     * @param section   The section.
     * @param title     Its title's lines.
     * @param continued Its title's lines on each page it carries on to.
     * @param entries   Each of its first entries' lines, as many as were wrapped.
     */
    private record Wrapped(
        BookSection section,
        List<Component> title,
        List<Component> continued,
        List<List<Component>> entries
    ) {
        // The section with its title and its first `count` entries wrapped
        static Wrapped of(BookSection section, Wording wording, int count) {
            return new Wrapped(
                section,
                lines(section.title()),
                continuedHeading(section.title(), wording),
                section.entries().subList(0, count).stream().map(BookLayout::lines).toList()
            );
        }

        // The section's pages with its first `kept` entries, then its `more` entry for the rest,
        // counting the entries that weren't wrapped
        List<List<Component>> pagesWithFirstNEntries(int kept) {
            final var pager = new Pager(continued);
            pager.add(title, false);
            entries.subList(0, kept).forEach(entry -> pager.add(entry, true));
            section.more().apply(section.entries().size() - kept).ifPresent(more -> pager.add(lines(more), true));
            return pager.pages();
        }
    }

    // The contents' pages, with each entry going to its section's start page, or showing the
    // widest page number if the starts aren't known yet
    private static List<List<Component>> contents(List<BookSection> sections, List<Integer> starts, Wording wording) {
        final var pager = new Pager(continuedHeading(wording.contents(), wording));
        pager.add(lines(wording.contents()), false);
        for (var index = 0; index < sections.size(); index++) {
            final var page = starts.isEmpty() ? WIDEST_PAGE : starts.get(index);
            pager.add(lines(contentsEntry(sections.get(index).title(), page, wording)), false);
        }
        return pager.pages();
    }

    // A contents entry, e.g. "Spotlight - 4", which goes to that page when clicked
    private static Component contentsEntry(Component title, int page, Wording wording) {
        return Component.empty()
            .append(wording.entry().apply(title, page))
            .withStyle(Style.EMPTY
                .withClickEvent(new ClickEvent.ChangePage(page))
                .withHoverEvent(new HoverEvent.ShowText(wording.goTo().apply(page))));
    }

    // The lines of the title as it's shown on each page its section carries on to, with the
    // continued wording after it, in the title's style. A title too long for `MAX_HEADING_LINES` is
    // cut short, ending in "..." right before the continued wording (e.g. "Most act... (cont.)").
    private static List<Component> continuedHeading(Component title, Wording wording) {
        final var continued = continuedWording(wording.continued(), lastStyle(title));
        final var whole = lines(Component.empty().append(title).append(continued));
        if (whole.size() <= MAX_HEADING_LINES) {
            return whole;
        }

        final var kept = largestThatFits(
            TextComponents.length(title.getString()),
            n -> cutHeading(title, n, continued).size() <= MAX_HEADING_LINES
        );
        return cutHeading(title, kept, continued);
    }

    // The heading's lines with the title cut short to its first `kept` characters, then the
    // continued wording
    private static List<Component> cutHeading(Component title, int kept, Component continued) {
        return lines(Component.empty().append(cutShort(title, kept)).append(continued));
    }

    // The continued wording in the given style, cut short to fit on one line
    private static Component continuedWording(String continued, Style style) {
        final var whole = Component.literal(continued).withStyle(style);
        if (TextWidths.width(whole) <= PAGE_WIDTH) {
            return whole;
        }

        final var kept = largestThatFits(
            TextComponents.length(continued),
            n -> TextWidths.width(cutShort(whole, n)) <= PAGE_WIDTH
        );
        return cutShort(whole, kept);
    }

    // The text's first `kept` characters, without a space at the end, then "..." in the style of
    // what's kept
    private static Component cutShort(Component text, int kept) {
        var length = kept;
        while (length > 0 && TextComponents.truncate(text, length).getString().endsWith(" ")) {
            length--;
        }

        final var cut = TextComponents.truncate(text, length);
        return Component.empty().append(cut).append(Component.literal(CUT).withStyle(lastStyle(cut)));
    }

    // The style of the text's last part, so text added after it looks the same. Templates style
    // the text inside a title rather than the title itself, so a title's own style is often empty
    private static Style lastStyle(Component text) {
        final var last = new Style[]{Style.EMPTY};
        text.visit(
            (style, content) -> {
                if (!content.isEmpty()) {
                    last[0] = style;
                }
                return Optional.empty();
            }, Style.EMPTY
        );
        return last[0];
    }

    // The text's lines, as it would be shown on a page
    private static List<Component> lines(Component text) {
        return TextComponents.splitLines(text).stream()
            .flatMap(line -> TextComponents.wrapToWidth(line, PAGE_WIDTH).stream())
            .toList();
    }

    private static int pageCount(List<List<List<Component>>> sections) {
        return sections.stream().mapToInt(List::size).sum();
    }

    private static Component join(List<Component> lines) {
        final var page = Component.empty();
        for (var index = 0; index < lines.size(); index++) {
            if (index > 0) {
                page.append("\n");
            }
            page.append(lines.get(index));
        }
        return page;
    }

    /**
     * Fills pages with lines, keeping each group of lines (e.g. an entry) on one page where it
     * can. Every page after the first starts with a heading (e.g. a title marked as carried on).
     */
    private static final class Pager {
        private final List<Component> continued;
        private final List<List<Component>> pages = new ArrayList<>();
        private List<Component> page = new ArrayList<>();
        // How many groups of lines are on the current page, counting its heading
        private int groups = 0;

        Pager(List<Component> continued) {
            this.continued = continued;
        }

        /**
         * Adds the lines after what's already there, with a blank line first if they're spaced and
         * not at the top of a page. Lines that don't fit on this page, but would fit on the next,
         * move to the next page, and lines too long for either carry on over it. The lines right
         * after a page's title or heading never move, so it isn't left on its own.
         */
        void add(List<Component> lines, boolean spaced) {
            final var fits = page.size() + gap(page.size(), spaced) + lines.size() <= PAGE_LINES;
            final var fitsNext = continued.size() + gap(continued.size(), spaced) + lines.size() <= PAGE_LINES;

            if (!fits && fitsNext && groups > 1) {
                newPage();
            } else if (gap(page.size(), spaced) > 0 && page.size() + 1 >= PAGE_LINES) {
                // No room for the blank line and a line after it
                newPage();
            }
            if (gap(page.size(), spaced) > 0) {
                page.add(Component.empty());
            }

            groups++;
            for (final var line : lines) {
                if (page.size() == PAGE_LINES) {
                    newPage();
                }
                page.add(line);
            }
        }

        List<List<Component>> pages() {
            if (!page.isEmpty()) {
                newPage();
            }
            return List.copyOf(pages);
        }

        // A blank line goes before spaced lines, unless they're at the top of a page
        private static int gap(int linesAbove, boolean spaced) {
            return spaced && linesAbove > 0 ? 1 : 0;
        }

        private void newPage() {
            pages.add(List.copyOf(page));
            page = new ArrayList<>(continued);
            groups = 1;
        }
    }
}
