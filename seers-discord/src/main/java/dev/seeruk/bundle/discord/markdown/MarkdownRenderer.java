package dev.seeruk.bundle.discord.markdown;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Writes the game's styled text as Discord's Markdown, as far as Discord can show its styles.
 */
public final class MarkdownRenderer {
    // Characters Discord's Markdown can treat specially. Discord shows any punctuation with a
    // backslash before it as it is.
    private static final Pattern SPECIAL = Pattern.compile("[\\\\*_~`|<>#\\-\\[\\]]");

    // A number and a full stop at the start of a line, which Discord turns into a numbered list
    private static final Pattern NUMBERED_LIST = Pattern.compile("(?m)^(\\s*\\d+)\\.(?=\\s)");

    private static final Pattern LINK = Pattern.compile("https?://\\S+");

    // Keeps markers from neighbouring runs of text apart (e.g. so bold then italic isn't read as
    // one run of asterisks)
    private static final String SEPARATOR = "\u200B"; // It's a zero-width space

    private MarkdownRenderer() {}

    /**
     * Escapes the text, so Discord shows it as it is, rather than as Markdown. Links are left as
     * they are, so Discord still links them.
     */
    public static String escape(String text) {
        final var escaped = new StringBuilder();
        final var links = LINK.matcher(text);
        var end = 0;

        while (links.find()) {
            escaped.append(escapeAll(text.substring(end, links.start()))).append(links.group());
            end = links.end();
        }

        return escaped.append(escapeAll(text.substring(end))).toString();
    }

    private static String escapeAll(String text) {
        final var escaped = SPECIAL.matcher(text).replaceAll("\\\\$0");
        return NUMBERED_LIST.matcher(escaped).replaceAll("$1\\\\.");
    }

    /**
     * The text as Discord's Markdown, with the styles Discord can show (e.g. bold) as markers, and
     * everything else escaped. Discord can't show colours, so they're left out.
     */
    public static String render(Component text) {
        final var markdown = new StringBuilder();
        var markedBefore = false;

        for (final var run : runs(text)) {
            final var markers = run.markers();
            final var core = run.text().strip();
            if (markers.isEmpty() || core.isEmpty()) {
                markdown.append(escape(run.text()));
                markedBefore = false;
                continue;
            }

            // Markers have to be right next to the text they mark, so spaces go outside them
            final var start = run.text().indexOf(core);
            final var leading = run.text().substring(0, start);
            if (markedBefore && leading.isEmpty()) {
                markdown.append(SEPARATOR);
            }

            markdown.append(leading)
                .append(markers)
                .append(escape(core))
                .append(new StringBuilder(markers).reverse())
                .append(run.text().substring(start + core.length()));
            markedBefore = run.text().endsWith(core);
        }

        return markdown.toString();
    }

    /**
     * A run of text that has the same Markdown style markers all the way through.
     */
    private record Run(String text, String markers) {}

    /**
     * The text, split into runs with the same Markdown style, so neighbouring pieces with the same
     * style are one run.
     */
    private static List<Run> runs(Component text) {
        final var runs = new ArrayList<Run>();
        text.visitUnbounded(
            (style, content) -> {
                if (!content.isEmpty()) {
                    final var markers = markers(style);
                    if (!runs.isEmpty() && runs.getLast().markers().equals(markers)) {
                        // The same markers as the last run, so it's joined onto it
                        runs.add(new Run(runs.removeLast().text() + content, markers));
                    } else {
                        runs.add(new Run(content, markers));
                    }
                }
                return Optional.empty();
            }, Style.EMPTY
        );
        return runs;
    }

    /**
     * The corresponding Markdown for styles that we can translate to Discord Markdown.
     */
    private static String markers(Style style) {
        return (style.isBold() ? "**" : "")
            + (style.isItalic() ? "*" : "")
            + (style.isUnderlined() ? "__" : "")
            + (style.isStrikethrough() ? "~~" : "");
    }
}
