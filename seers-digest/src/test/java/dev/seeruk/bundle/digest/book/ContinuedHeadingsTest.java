package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.testing.TextChunks;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.seeruk.bundle.core.testing.TextChunks.chunk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ContinuedHeadingsTest {
    // Lines are 19 a's wide (most letters are 6 pixels wide, and pages are 114)

    private static final String CONTINUED = " (cont.)";

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // The heading's lines, as plain text
    private static List<String> heading(Component title, String continued) {
        return ContinuedHeadings.of(title, continued).stream().map(Component::getString).toList();
    }

    @Test
    void cutsTitlesToThreeLines() {
        final var heading = heading(Component.literal("aaaa ".repeat(30).strip()), CONTINUED);

        assertEquals(3, heading.size(), "Title took more than 3 lines: " + heading);
        assertTrue(heading.get(2).endsWith("... (cont.)"), "Title wasn't cut before the continued wording: " + heading);
        assertFalse(String.join(" ", heading).contains(" ..."), "Title was cut after a space: " + heading);
    }

    @Test
    void keepsTitlesThatFitInThreeLines() {
        // Wrapped at the continued wording's space
        assertEquals(
            List.of("a".repeat(19), "a".repeat(19), "(cont.)"),
            heading(Component.literal("a".repeat(19 * 2)), CONTINUED)
        );
    }

    @Test
    void cutsTheContinuedWordingToOneLine() {
        final var heading = heading(Component.literal("One"), " " + "b".repeat(40));

        assertEquals(2, heading.size(), "Continued wording took more than one line: " + heading);
        assertEquals("One", heading.get(0));
        assertTrue(heading.get(1).matches("b+\\.\\.\\."), "Continued wording wasn't cut to one line: " + heading);
    }

    @Test
    void marksTitlesInTheTitlesStyle() {
        final var style = Style.EMPTY.withBold(true).withColor(ChatFormatting.DARK_RED);
        final var heading = ContinuedHeadings.of(Component.literal("One").withStyle(style), CONTINUED);

        assertEquals(List.of(chunk("One", style), chunk(" (cont.)", style)), TextChunks.chunks(heading.getFirst()));
    }

    @Test
    void marksTitlesInTheStyleTemplatesGiveThem() {
        // Templates style the text inside the title, rather than the title itself
        final var style = Style.EMPTY.withBold(true).withColor(ChatFormatting.DARK_RED);
        final var title = Component.empty().append(Component.literal("One").withStyle(style));
        final var heading = ContinuedHeadings.of(title, CONTINUED);

        assertEquals(List.of(chunk("One", style), chunk(" (cont.)", style)), TextChunks.chunks(heading.getFirst()));
    }
}
