package dev.seeruk.bundle.digest.book;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Fills pages with lines, keeping each group of lines (e.g. an entry) on one page where it can.
 * Every page after the first starts with a heading (e.g. a title marked as carried on).
 */
final class Pager {
    private final List<Component> continued;
    private final List<List<Component>> pages = new ArrayList<>();
    private List<Component> page = new ArrayList<>();
    // How many groups of lines are on the current page, counting its heading
    private int groups = 0;

    // How far the pages had been filled: the finished pages, and the lines and groups on the
    // current one
    record Position(int finishedPages, int lines, int groups) {}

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
            if (page.size() == BookLayout.PAGE_LINES) {
                newPage();
            }
            page.add(line);
        }
    }

    // Whether that many lines, added now, would end within `maxPages`
    boolean canAdd(int lines, boolean spaced, int maxPages) {
        if (startsNextPage(lines, spaced)) {
            final var laterPages = maxPages - pages.size() - 1;
            final var room = laterPages * (BookLayout.PAGE_LINES - continued.size()) - gap(continued.size(), spaced);
            return lines <= room;
        }

        return lines <= remainingLines(maxPages) - gap(page.size(), spaced);
    }

    // Whether that many lines, added now, would move to the next page
    private boolean startsNextPage(int lines, boolean spaced) {
        final var gap = gap(page.size(), spaced);
        final var fits = page.size() + gap + lines <= BookLayout.PAGE_LINES;
        final var fitsNext = continued.size() + gap(continued.size(), spaced) + lines <= BookLayout.PAGE_LINES;

        // They also move if this page has no room for the blank line and a line after it
        return (!fits && fitsNext && groups > 1) || (gap > 0 && page.size() + 1 >= BookLayout.PAGE_LINES);
    }

    int pageCount() {
        return pages.size() + (page.isEmpty() ? 0 : 1);
    }

    // How many more lines fit within `maxPages`, including the blank line before a spaced group
    int remainingLines(int maxPages) {
        final var laterPages = maxPages - pages.size() - 1;
        return BookLayout.PAGE_LINES - page.size() + laterPages * (BookLayout.PAGE_LINES - continued.size());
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
