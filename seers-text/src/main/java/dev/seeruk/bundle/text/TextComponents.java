package dev.seeruk.bundle.text;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.text.BreakIterator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Utilities for working with styled text {@link Component}s.
 */
public final class TextComponents {
    /**
     * The most marks (e.g. accents) one character can have stacked on it, which is enough for
     * scripts like Thai or Hebrew, but not for "zalgo" text, which piles them up past the line.
     */
    public static final int MAX_MARKS = 3;

    private TextComponents() {}

    /**
     * One chunk of text with its style.
     */
    private record Chunk(String text, Style style) {}

    /**
     * Splits text into lines at each line break, while retaining styling, so styled text that spans
     * a line break stays styled on both lines.
     */
    public static List<Component> splitLines(Component text) {
        return splitLines(text, Integer.MAX_VALUE);
    }

    /**
     * The text's first {@code maxLines} lines, split as {@link #splitLines(Component)} does.
     */
    public static List<Component> splitLines(Component text, int maxLines) {
        if (maxLines <= 0) {
            return List.of();
        }

        final var lines = new ArrayList<Component>();
        var line = Component.empty();

        for (final var chunk : chunks(text)) {
            var start = 0;
            for (var end = chunk.text().indexOf('\n'); end >= 0; end = chunk.text().indexOf('\n', start)) {
                append(line, chunk.text().substring(start, end), chunk.style());
                lines.add(line);
                if (lines.size() == maxLines) {
                    return lines;
                }

                line = Component.empty();
                start = end + 1;
            }
            append(line, chunk.text().substring(start), chunk.style());
        }

        lines.add(line);
        return lines;
    }

    /**
     * Wraps a line of text into lines of at most {@code maxLength} characters (see
     * {@link #length}), keeping its styling. Lines are broken at spaces where possible (dropping
     * the space), and words longer than a whole line are broken wherever they need to be, though
     * never inside a character.
     */
    public static List<Component> wrap(Component line, int maxLength) {
        final var text = line.getString();
        final var breaks = characterBreaks(text);
        final var widths = new int[breaks.length - 1];
        Arrays.fill(widths, 1);
        return wrap(line, chunks(line), text, breaks, widths, maxLength, Integer.MAX_VALUE);
    }

    /**
     * Wraps a line of text into lines at most {@code maxWidth} pixels wide in the default font (see
     * {@link TextWidths}), keeping its styling, and breaking lines as {@link #wrap} does.
     */
    public static List<Component> wrapToWidth(Component line, int maxWidth) {
        return wrapToWidth(line, maxWidth, Integer.MAX_VALUE);
    }

    /**
     * The line's first {@code maxLines} lines, wrapped as {@link #wrapToWidth(Component, int)}
     * does. Only the part of it that could fit in them is measured, so long text is quicker.
     */
    public static List<Component> wrapToWidth(Component line, int maxWidth, int maxLines) {
        if (maxLines <= 0) {
            return List.of();
        }

        final var chunks = chunks(line);
        final var text = line.getString();
        // Each character takes at least a pixel, and each line can also drop the space it breaks
        // at. One character more is measured, to see where the last line breaks, so the lines are
        // the same as wrapping all of it would give.
        final var maxCharacters = (int) Math.min(text.length(), (Math.max(1, maxWidth) + 1L) * maxLines + 1);
        final var breaks = characterBreaks(text, maxCharacters);
        final var widths = new int[breaks.length - 1];

        // Each character is measured by the style of the chunk it starts in, even if it's split
        // across differently styled chunks. `chunkEnd` is where the current chunk ends in the text.
        var chunk = 0;
        var chunkEnd = chunks.isEmpty() ? 0 : chunks.getFirst().text().length();
        for (var character = 0; character < widths.length; character++) {
            final var start = breaks[character];
            while (start >= chunkEnd) {
                chunk++;
                chunkEnd += chunks.get(chunk).text().length();
            }
            final var bold = chunks.get(chunk).style().isBold();
            widths[character] = TextWidths.characterWidth(text, start, breaks[character + 1], bold);
        }
        return wrap(line, chunks, text, breaks, widths, maxWidth, maxLines);
    }

    // Wraps the line into at most `maxLines` lines, each at most `max` wide, given its chunks, its
    // text, where each of its characters starts (and where it ends), and how wide each is. At
    // least one character goes on each line, so a character wider than a line can't loop forever.
    private static List<Component> wrap(
        Component line,
        List<Chunk> chunks,
        String text,
        int[] breaks,
        int[] widths,
        int max,
        int maxLines
    ) {
        final var characters = breaks.length - 1;
        if (Arrays.stream(widths).sum() <= max) {
            return List.of(line);
        }

        final var lines = new ArrayList<Component>();
        var start = 0;
        var end = fits(widths, start, max);

        while (end < characters) {
            final var space = lastSpace(text, breaks, start, end);
            if (space > start) {
                lines.add(slice(chunks, breaks[start], breaks[space]));
                start = space + 1;
            } else {
                lines.add(slice(chunks, breaks[start], breaks[end]));
                start = end;
            }
            if (lines.size() == maxLines) {
                return lines;
            }
            end = fits(widths, start, max);
        }

        lines.add(slice(chunks, breaks[start], breaks[characters]));
        return lines;
    }

    // Where a line starting at the given character ends, if as many characters as fit go on it
    private static int fits(int[] widths, int start, int max) {
        var end = start;
        var width = 0;
        while (end < widths.length && (end == start || width + widths[end] <= max)) {
            width += widths[end];
            end++;
        }
        return end;
    }

    /**
     * Centres a line within {@code width} pixels in the default font (see {@link TextWidths}), by
     * padding it with spaces, so it's within 2 pixels of the centre. A line as wide as that, or
     * wider, and an empty line, are left as they are.
     */
    public static Component centre(Component line, int width) {
        // Half the free space, rounded to the nearest whole space
        final var space = TextWidths.width(" ", false);
        final var spaces = (width - TextWidths.width(line) + space) / (2 * space);
        if (spaces <= 0 || line.getString().isEmpty()) {
            return line;
        }
        return Component.literal(" ".repeat(spaces)).append(line);
    }

    /**
     * How many characters the text shows, so an emoji counts as one, even one made of several
     * others (e.g. a family emoji).
     */
    public static int length(String text) {
        return characterBreaks(text).length - 1;
    }

    /**
     * Whether any character in the text has more than {@link #MAX_MARKS} marks stacked on it,
     * after combining the marks that can be (e.g. "e" and an acute accent into "é"). Spacing marks
     * (e.g. most Hindi vowel signs) sit beside a character, so they don't count.
     */
    public static boolean hasTooManyMarks(String text) {
        var stacked = 0;
        for (final var point : Normalizer.normalize(text, Normalizer.Form.NFC).codePoints().toArray()) {
            final var type = Character.getType(point);
            if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK) {
                stacked++;
            } else {
                stacked = 0;
            }
            if (stacked > MAX_MARKS) {
                return true;
            }
        }

        return false;
    }

    /**
     * Truncates the given text to at most the given number of UTF-16 units (i.e. as measured by
     * {@link String#length}, not by {@link #length(String)}), without cutting a character (e.g. an
     * emoji) in half. So the result can be a little shorter than the limit.
     */
    public static String truncate(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        final var characters = BreakIterator.getCharacterInstance(Locale.ROOT);
        characters.setText(text);
        return text.substring(0, characters.preceding(maxLength + 1));
    }

    /**
     * Cuts styled text down to at most {@code maxLength} characters (see {@link #length}), keeping
     * its styling, and without cutting a character (e.g. an emoji) in half.
     */
    public static Component truncate(Component text, int maxLength) {
        // Where each character starts in the text, and where the text ends
        final var breaks = characterBreaks(text.getString());
        if (breaks.length - 1 <= maxLength) {
            return text;
        }

        return slice(chunks(text), 0, breaks[maxLength]);
    }

    private static int[] characterBreaks(String text) {
        return characterBreaks(text, text.length());
    }

    // Where each of the text's first `maxCharacters` characters starts, then where the last ends
    private static int[] characterBreaks(String text, int maxCharacters) {
        // Each printable ASCII character is a whole character on its own, so text of only those is
        // split at every `char`, without a `BreakIterator`, which is slower. The `char` after the
        // last is checked too, as it could join onto it (e.g. an accent).
        final var count = Math.min(text.length(), maxCharacters);
        if (text.chars().limit(count + 1L).allMatch(unit -> unit >= ' ' && unit <= '~')) {
            return IntStream.rangeClosed(0, count).toArray();
        }

        final var iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(text);

        final var breaks = IntStream.builder().add(iterator.first());
        for (var character = 0; character < maxCharacters; character++) {
            final var end = iterator.next();
            if (end == BreakIterator.DONE) {
                break;
            }
            breaks.add(end);
        }

        return breaks.build().toArray();
    }

    /**
     * The last character from {@code start} to {@code end} (both inclusive) that's a space, or
     * {@code start} if there isn't one after it.
     */
    private static int lastSpace(String text, int[] breaks, int start, int end) {
        for (var character = end; character > start; character--) {
            // A space on its own, not one with a combining mark on it
            if (text.charAt(breaks[character]) == ' ' && breaks[character + 1] - breaks[character] == 1) {
                return character;
            }
        }

        return start;
    }

    private static List<Chunk> chunks(Component text) {
        final var chunks = new ArrayList<Chunk>();
        text.visitUnbounded(
            (style, content) -> {
                chunks.add(new Chunk(content, style));
                return Optional.empty();
            }, Style.EMPTY
        );
        return chunks;
    }

    /**
     * Finds the styled text between two positions in a list of chunks' combined plain text.
     *
     * <p>This function is a bit more complex because we want to use offsets across the whole text
     * (i.e. what's represented by the list of chunks), but we have to dive into the chunks to
     * extract it, and we have to do so correctly. Correctly meaning, with the right styling.
     */
    private static Component slice(List<Chunk> chunks, int from, int to) {
        final var slice = Component.empty();
        // Where the current chunk starts in the combined text
        var chunkStart = 0;

        for (final var chunk : chunks) {
            final var length = chunk.text().length();

            // For each chunk, we need to adjust our start and end so that we're pulling out the
            // right text, offsetting it by what we've already pulled out. These are clamped to the
            // size of the chunk (if our from and to span multiple chunks, our chunkStart should
            // fall inside the current chunk, but the end may fall outside it, so it's clamped and
            // the rest falls into the next chunk).
            final var start = Math.clamp(from - chunkStart, 0, length);
            final var end = Math.clamp(to - chunkStart, 0, length);

            append(slice, chunk.text().substring(start, end), chunk.style());
            chunkStart += length;
        }

        return slice;
    }

    private static void append(MutableComponent line, String text, Style style) {
        if (!text.isEmpty()) {
            line.append(Component.literal(text).withStyle(style));
        }
    }
}
