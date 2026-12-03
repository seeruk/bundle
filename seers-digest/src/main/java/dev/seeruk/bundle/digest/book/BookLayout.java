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
import java.util.stream.Stream;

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
     * @param pages       Every page, in order.
     * @param leftOut     Sections that didn't fit within {@link #MAX_PAGES}, which were left out.
     * @param adjustments Sections that were changed to fit their {@code maxPages}, other than those
     *                    in {@code leftOut}.
     */
    public record LaidOut(List<Component> pages, List<BookSection> leftOut, List<SectionAdjustment> adjustments) {}

    /**
     * How a section was changed to fit its {@code maxPages}.
     */
    public enum Adjustment {
        /** Its title alone takes more than its {@code maxPages}, so it was left out. */
        TITLE_TOO_LONG,
        /**
         * Its {@code more} entry didn't fit, even with no entries, so it was cut short, or left out
         * if there was no room for any of it.
         */
        MORE_CUT_SHORT
    }

    /**
     * A section that was changed to fit its {@code maxPages}.
     *
     * @param section    The section.
     * @param adjustment How it was changed.
     */
    public record SectionAdjustment(BookSection section, Adjustment adjustment) {}

    // A section's pages, and how it was changed to fit its `maxPages`, if it was. A section left
    // out for its title has no pages.
    private record SectionPages(
        BookSection section,
        List<List<Component>> pages,
        Optional<Adjustment> adjustment
    ) {}

    // The contents' title, cut short to one page, and its lines on each page they carry on to
    private record ContentsHeading(List<Component> title, List<Component> continued) {
        static ContentsHeading of(Wording wording) {
            final var wrapped = lines(wording.contents(), PAGE_LINES + 1);
            if (wrapped.size() <= PAGE_LINES) {
                return new ContentsHeading(wrapped, continuedHeading(wording.contents(), wording));
            }

            final var title = List.copyOf(wrapped.subList(0, PAGE_LINES));
            return new ContentsHeading(title, continuedHeading(join(title), wording));
        }
    }

    // The contents' pages, linking to the first `kept` sections, which start after the
    // `reservedPages` pages kept for the contents
    private record ContentsLayout(int kept, int reservedPages, List<List<Component>> pages) {}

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
     * Lays out the cover, the contents, and the sections. The cover and the contents heading are
     * cut short to one page. Sections are left out from the end, whole, until the book fits within
     * {@link #MAX_PAGES}.
     */
    public static LaidOut layOut(WrittenBook book) {
        final var wording = book.wording();
        final var heading = ContentsHeading.of(wording);
        final var allSections = book.sections().stream().map(section -> pagesOf(section, wording)).toList();
        final var sections = allSections.stream().filter(section -> !section.pages().isEmpty()).toList();
        final var contents = fitContents(sections, heading, wording);
        final var keptSections = sections.subList(0, contents.kept());

        final var pages = new ArrayList<List<Component>>();
        pages.add(lines(book.cover(), PAGE_LINES).stream()
            .map(line -> book.centredCover() ? TextComponents.centre(line, PAGE_WIDTH) : line)
            .toList());
        pages.addAll(contents.pages());
        keptSections.forEach(section -> pages.addAll(section.pages()));

        return new LaidOut(
            pages.stream().map(BookLayout::join).toList(),
            sections.subList(contents.kept(), sections.size()).stream().map(SectionPages::section).toList(),
            adjustments(allSections, keptSections)
        );
    }

    // How the sections were changed to fit their `maxPages`: those left out for their title, then
    // those kept. Sections left out to fit `MAX_PAGES` aren't in the book, so they're skipped.
    private static List<SectionAdjustment> adjustments(List<SectionPages> all, List<SectionPages> kept) {
        return Stream.concat(all.stream().filter(section -> section.pages().isEmpty()), kept.stream())
            .flatMap(section -> section.adjustment().stream()
                .map(adjustment -> new SectionAdjustment(section.section(), adjustment)))
            .toList();
    }

    // The contents for as many sections as fit within `MAX_PAGES`, from the first, with the page
    // each starts on
    private static ContentsLayout fitContents(List<SectionPages> sections, ContentsHeading heading, Wording wording) {
        var kept = sections.size();
        var contentsPages = contents(sections, List.of(), heading, wording).size();

        while (kept > 0 && 1 + contentsPages + pageCount(sections.subList(0, kept)) > MAX_PAGES) {
            kept--;
            contentsPages = contents(sections.subList(0, kept), List.of(), heading, wording).size();
        }

        final var fitted = contentsWithStarts(sections.subList(0, kept), contentsPages, heading, wording);
        if (kept == sections.size() || fitted.pages().size() >= contentsPages) {
            return fitted;
        }

        return withRestoredSections(sections, fitted, heading, wording);
    }

    // The contents with more sections put back, if real page numbers shrank the contents enough to
    // fit them, or `fitted` if not. Sections are put back in order while the contents, as they
    // are, still fit in the pages left. The contents are laid out again with them, and kept if
    // they still fit.
    private static ContentsLayout withRestoredSections(
        List<SectionPages> sections, ContentsLayout fitted, ContentsHeading heading, Wording wording
    ) {
        var kept = fitted.kept();
        var contentsBudget = MAX_PAGES - 1 - pageCount(sections.subList(0, kept));
        while (kept < sections.size()) {
            final var sectionPages = sections.get(kept).pages().size();
            if (contentsBudget - sectionPages < fitted.pages().size()) {
                break;
            }

            contentsBudget -= sectionPages;
            kept++;
        }
        if (kept == fitted.kept()) {
            return fitted;
        }

        final var retry = contentsWithStarts(sections.subList(0, kept), contentsBudget, heading, wording);
        if (retry.pages().size() == retry.reservedPages()) {
            return retry;
        }
        return fitted;
    }

    // The contents with the page each section starts on, after `reservedPages` pages for the
    // contents. Contents that take fewer pages move every section forward, which can only make
    // their page numbers narrower, so they're laid out again until they stop shrinking.
    private static ContentsLayout contentsWithStarts(
        List<SectionPages> sections, int reservedPages, ContentsHeading heading, Wording wording
    ) {
        var pages = contents(sections, starts(sections, reservedPages), heading, wording);
        while (pages.size() < reservedPages) {
            reservedPages = pages.size();
            pages = contents(sections, starts(sections, reservedPages), heading, wording);
        }

        return new ContentsLayout(sections.size(), reservedPages, pages);
    }

    // The page each section starts on, after the cover, the contents, and every section before it
    private static List<Integer> starts(List<SectionPages> sections, int contentsPages) {
        final var starts = new ArrayList<Integer>();
        var next = 2 + contentsPages;
        for (final var section : sections) {
            starts.add(next);
            next += section.pages().size();
        }
        return starts;
    }

    // The section's pages, with as many of its entries as fit in its `maxPages`, then its `more`
    // entry for the rest
    private static SectionPages pagesOf(BookSection section, Wording wording) {
        final var maxPages = section.maxPages();
        final var pager = new Pager(continuedHeading(section.title(), wording));
        pager.add(lines(section.title()), false);
        if (maxPages == 0) {
            section.entries().forEach(entry -> pager.add(lines(entry), true));
            more(section, section.entries().size()).ifPresent(more -> pager.add(lines(more), true));
            return new SectionPages(section, pager.pages(), Optional.empty());
        }

        if (pager.pageCount() > maxPages) {
            return new SectionPages(section, List.of(), Optional.of(Adjustment.TITLE_TOO_LONG));
        }

        final var ends = new ArrayList<Pager.Position>();
        ends.add(pager.position());
        for (final var entry : section.entries()) {
            // Wrapped to one line more than there's room for, so an entry that's too long is
            // spotted without wrapping all of it
            final var entryLines = lines(entry, pager.remainingLines(maxPages) + 1);
            if (!pager.canAdd(entryLines.size(), true, maxPages)) {
                break;
            }

            pager.add(entryLines, true);
            ends.add(pager.position());
        }

        return pagesWithMore(section, pager, ends);
    }

    // The section's pages with the entries the pager has, which end at each of `ends`, then its
    // `more` entry, if it has one. The `more` entry can change with how many are left out, so if
    // it doesn't fit, entries are taken off the end until it does, reusing the pages before them.
    // If it never fits whole, it's cut short after the most entries that leave room for some of it.
    private static SectionPages pagesWithMore(BookSection section, Pager pager, List<Pager.Position> ends) {
        final var maxPages = section.maxPages();
        Optional<List<List<Component>>> cutShort = Optional.empty();
        for (var kept = ends.size() - 1; kept >= 0; kept--) {
            pager.rewindTo(ends.get(kept));
            final var more = more(section, kept);
            if (more.isEmpty()) {
                return new SectionPages(section, pager.pages(), Optional.empty());
            }

            // Wrapped to one line more than there's room for, so one that's too long is spotted
            // without wrapping all of it
            final var moreLines = lines(more.get(), pager.remainingLines(maxPages) + 1);
            if (pager.canAdd(moreLines.size(), true, maxPages)) {
                pager.add(moreLines, true);
                return new SectionPages(section, pager.pages(), Optional.empty());
            }

            if (cutShort.isEmpty()) {
                final var fitting = largestThatFits(moreLines.size(), lines -> pager.canAdd(lines, true, maxPages));
                if (fitting > 0) {
                    pager.add(moreLines.subList(0, fitting), true);
                    cutShort = Optional.of(pager.pages());
                }
            }
        }

        return new SectionPages(section, cutShort.orElseGet(pager::pages), Optional.of(Adjustment.MORE_CUT_SHORT));
    }

    // The `more` entry for the entries after the first `kept`
    private static Optional<Component> more(BookSection section, int kept) {
        return section.more().apply(section.entries().size() - kept);
    }

    // The largest count from 0 to `max` that fits, e.g. how many characters or lines can be kept.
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

    // The contents' pages, with each entry going to its section's start page, or showing the
    // widest page number if the starts aren't known yet
    private static List<List<Component>> contents(
        List<SectionPages> sections, List<Integer> starts, ContentsHeading heading, Wording wording
    ) {
        final var pager = new Pager(heading.continued());
        pager.add(heading.title(), false);
        for (var index = 0; index < sections.size(); index++) {
            final var page = starts.isEmpty() ? WIDEST_PAGE : starts.get(index);
            pager.add(lines(contentsEntry(sections.get(index).section().title(), page, wording)), false);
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

    // The text's first `maxLines` lines, as it would be shown on a page. Only those are wrapped,
    // so it's quicker than wrapping all of it when only the first few are needed.
    private static List<Component> lines(Component text, int maxLines) {
        final var wrapped = new ArrayList<Component>();
        for (final var line : TextComponents.splitLines(text, maxLines)) {
            wrapped.addAll(TextComponents.wrapToWidth(line, PAGE_WIDTH, maxLines - wrapped.size()));
            if (wrapped.size() == maxLines) {
                break;
            }
        }
        return wrapped;
    }

    private static int pageCount(List<SectionPages> sections) {
        return sections.stream().mapToInt(section -> section.pages().size()).sum();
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

        // How far the pages had been filled: the finished pages, and the lines and groups on the
        // current one
        private record Position(int finishedPages, int lines, int groups) {}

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
            if (startsNextPage(lines.size(), spaced)) {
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

        // Whether that many lines, added now, would end within `maxPages`
        boolean canAdd(int lines, boolean spaced, int maxPages) {
            if (startsNextPage(lines, spaced)) {
                final var laterPages = maxPages - pages.size() - 1;
                final var room = laterPages * (PAGE_LINES - continued.size()) - gap(continued.size(), spaced);
                return lines <= room;
            }

            return lines <= remainingLines(maxPages) - gap(page.size(), spaced);
        }

        // Whether that many lines, added now, would move to the next page
        private boolean startsNextPage(int lines, boolean spaced) {
            final var gap = gap(page.size(), spaced);
            final var fits = page.size() + gap + lines <= PAGE_LINES;
            final var fitsNext = continued.size() + gap(continued.size(), spaced) + lines <= PAGE_LINES;

            // They also move if this page has no room for the blank line and a line after it
            return (!fits && fitsNext && groups > 1) || (gap > 0 && page.size() + 1 >= PAGE_LINES);
        }

        int pageCount() {
            return pages.size() + (page.isEmpty() ? 0 : 1);
        }

        // How many more lines fit within `maxPages`, including the blank line before a spaced group
        int remainingLines(int maxPages) {
            final var laterPages = maxPages - pages.size() - 1;
            return PAGE_LINES - page.size() + laterPages * (PAGE_LINES - continued.size());
        }

        Position position() {
            return new Position(pages.size(), page.size(), groups);
        }

        // Takes off everything added since the position
        void rewindTo(Position position) {
            if (position.finishedPages() < pages.size()) {
                page = new ArrayList<>(pages.get(position.finishedPages()));
                pages.subList(position.finishedPages(), pages.size()).clear();
            }
            page.subList(position.lines(), page.size()).clear();
            groups = position.groups();
        }

        List<List<Component>> pages() {
            if (page.isEmpty()) {
                return List.copyOf(pages);
            }

            final var all = new ArrayList<>(pages);
            all.add(List.copyOf(page));
            return List.copyOf(all);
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
