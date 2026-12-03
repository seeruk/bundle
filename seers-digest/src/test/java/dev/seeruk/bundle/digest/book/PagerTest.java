package dev.seeruk.bundle.digest.book;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class PagerTest {
    // Pages are 13 lines tall (see `BookLayout.PAGE_LINES`). Each pager starts with a title, as a
    // section does, and starts each page after the first with the heading "Heading".

    private static final List<Component> HEADING = List.of(Component.literal("Heading"));

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Pager titled() {
        final var pager = new Pager(HEADING);
        pager.add(List.of(Component.literal("Title")), false);
        return pager;
    }

    // The given number of lines, numbered from 1
    private static List<Component> lines(int count) {
        return numbered(1, count).stream().<Component>map(Component::literal).toList();
    }

    private static List<String> numbered(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(Integer::toString).toList();
    }

    // Each page's lines, as plain text
    private static List<List<String>> pages(Pager pager) {
        return pager.pages().stream().map(page -> page.stream().map(Component::getString).toList()).toList();
    }

    @SafeVarargs
    private static List<String> concat(List<String>... parts) {
        return Stream.of(parts).flatMap(List::stream).toList();
    }

    @Test
    void separatesSpacedLinesWithABlankLine() {
        final var pager = titled();
        pager.add(lines(2), true);
        pager.add(lines(1), true);

        assertEquals(List.of(List.of("Title", "", "1", "2", "", "1")), pages(pager));
    }

    @Test
    void movesLinesThatDoNotFitToTheNextPageWhole() {
        final var pager = titled();
        pager.add(lines(10), true);
        pager.add(lines(5), true);

        assertEquals(
            List.of(concat(List.of("Title", ""), numbered(1, 10)), concat(List.of("Heading", ""), numbered(1, 5))),
            pages(pager)
        );
    }

    @Test
    void carriesLinesLongerThanAPageOverTheNextPage() {
        final var pager = titled();
        pager.add(lines(3), true);
        pager.add(lines(20), true);

        final var pages = pages(pager);
        assertEquals(concat(List.of("Title", ""), numbered(1, 3), List.of(""), numbered(1, 7)), pages.get(0));
        // Carrying on with the same lines, so without a blank line after the heading
        assertEquals(concat(List.of("Heading"), numbered(8, 19)), pages.get(1));
        assertEquals(List.of("Heading", "20"), pages.get(2));
    }

    @Test
    void neverLeavesATitleOnItsOwn() {
        final var pager = titled();
        pager.add(lines(12), true);

        assertEquals(
            List.of(concat(List.of("Title", ""), numbered(1, 11)), List.of("Heading", "12")),
            pages(pager)
        );
    }

    @Test
    void canAddMatchesWhetherAddingStaysWithinMaxPages() {
        // Whatever the number of lines, whether they're spaced, and whether they move to the next
        // page or carry over it
        for (final var spaced : List.of(true, false)) {
            for (var count = 1; count <= 30; count++) {
                final var pager = titled();
                pager.add(lines(10), true);

                final var canAdd = pager.canAdd(count, spaced, 2);
                pager.add(lines(count), spaced);

                assertEquals(pages(pager).size() <= 2, canAdd, count + " lines, spaced: " + spaced);
            }
        }
    }

    @Test
    void countsTheLinesLeftOnEveryPageUpToMaxPages() {
        // 12 after the title, then 12 after the heading on the next page
        assertEquals(24, titled().remainingLines(2));
    }

    @Test
    void rewindsToHowFarThePagesHadBeenFilled() {
        final var pager = titled();
        pager.add(lines(3), true);
        final var position = pager.position();
        pager.add(lines(20), true);
        pager.add(lines(5), true);

        pager.rewindTo(position);
        pager.add(lines(1), true);

        final var expected = titled();
        expected.add(lines(3), true);
        expected.add(lines(1), true);
        assertEquals(pages(expected), pages(pager));
    }
}
