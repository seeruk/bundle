package dev.seeruk.bundle.core.testing;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Styled text as each run of text and its style, so tests don't depend on how its components
 * are nested.
 */
public final class TextChunks {
    private TextChunks() {}

    public record Chunk(String text, Style style) {}

    public static Chunk chunk(String text, Style style) {
        return new Chunk(text, style);
    }

    public static List<Chunk> chunks(Component text) {
        final var chunks = new ArrayList<Chunk>();
        text.visitUnbounded(
            (style, content) -> {
                if (!content.isEmpty()) {
                    chunks.add(new Chunk(content, style));
                }
                return Optional.empty();
            }, Style.EMPTY
        );
        return chunks;
    }

    /**
     * Each run of the text as a component of its own, with its style.
     */
    public static List<Component> flatList(Component text) {
        return chunks(text).stream()
            .<Component>map(chunk -> Component.literal(chunk.text()).withStyle(chunk.style()))
            .toList();
    }

    /**
     * The text shown when the style's text is hovered, as plain text, if it shows any.
     */
    public static Optional<String> hoverText(Style style) {
        if (!(style.getHoverEvent() instanceof HoverEvent.ShowText text)) {
            return Optional.empty();
        }
        return Optional.of(text.value().getString());
    }
}
