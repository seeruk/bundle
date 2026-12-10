package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.text.TextComponents;
import dev.seeruk.bundle.text.TextWidths;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.List;
import java.util.Optional;

/**
 * Utilities for the headings on each page a section or the contents carry on to.
 */
final class ContinuedHeadings {
    // The most lines a heading takes, so the pages it's on always have room for what carries on
    private static final int MAX_HEADING_LINES = 3;

    // Ends text that's been cut short to fit
    private static final String CUT = "...";

    private ContinuedHeadings() {}

    // The lines of the title as it's shown on each page its section or the contents carry on to,
    // with the continued wording after it, in the title's style. A title too long for
    // `MAX_HEADING_LINES` is cut short, ending in "..." right before the continued wording (e.g.
    // "Most act... (cont.)").
    static List<Component> of(Component title, String continued) {
        final var ending = continuedWording(continued, lastStyle(title));
        final var whole = BookLayout.lines(Component.empty().append(title).append(ending));
        if (whole.size() <= MAX_HEADING_LINES) {
            return whole;
        }

        final var kept = BookLayout.largestThatFits(
            TextComponents.length(title.getString()),
            n -> cutHeading(title, n, ending).size() <= MAX_HEADING_LINES
        );
        return cutHeading(title, kept, ending);
    }

    // The heading's lines with the title cut short to its first `kept` characters, then the
    // continued wording
    private static List<Component> cutHeading(Component title, int kept, Component continued) {
        return BookLayout.lines(Component.empty().append(cutShort(title, kept)).append(continued));
    }

    // The continued wording in the given style, cut short to fit on one line
    private static Component continuedWording(String continued, Style style) {
        final var whole = Component.literal(continued).withStyle(style);
        if (TextWidths.width(whole) <= BookLayout.PAGE_WIDTH) {
            return whole;
        }

        final var kept = BookLayout.largestThatFits(
            TextComponents.length(continued),
            n -> TextWidths.width(cutShort(whole, n)) <= BookLayout.PAGE_WIDTH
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
        text.visitUnbounded(
            (style, content) -> {
                if (!content.isEmpty()) {
                    last[0] = style;
                }
                return Optional.empty();
            }, Style.EMPTY
        );
        return last[0];
    }
}
