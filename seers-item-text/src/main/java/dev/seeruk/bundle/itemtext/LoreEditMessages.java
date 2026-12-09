package dev.seeruk.bundle.itemtext;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * What to tell a player after they've edited their item's lore.
 */
public final class LoreEditMessages {
    private LoreEditMessages() {}

    /**
     * The message for the result of editing the lore, with a preview of the lore if it was edited.
     */
    public static Component of(LoreEditResult result, ItemTextConfig.LoreMessages messages) {
        return switch (result) {
            case LoreEditResult.Edited edited ->
                messages.updated().format(Map.of("lore", preview(edited.edited(), messages)));
            case LoreEditResult.MaxLinesExceeded failure -> messages.tooManyLines().format(Map.of(
                "max_lines", Component.literal(String.valueOf(failure.maxLines())),
                "lines", Component.literal(String.valueOf(failure.resultingLines()))
            ));
            case LoreEditResult.TooManyMarks failure -> messages.tooManyAccents().format(Map.of(
                "max_accents", Component.literal(String.valueOf(failure.maxMarks()))
            ));
        };
    }

    /**
     * Constructs a preview of the lore lines as a single component, numbering each line.
     */
    private static Component preview(List<Component> lines, ItemTextConfig.LoreMessages messages) {
        final var styled = new ItemLore(lines).styledLines();
        if (styled.isEmpty()) {
            return messages.none().format(Map.of());
        }

        final var numbered = IntStream.range(0, styled.size())
            .mapToObj(i -> messages.line().format(Map.of(
                "number", Component.literal(String.valueOf(i + 1)),
                "line", styled.get(i)
            )))
            .toList();

        return ComponentUtils.formatList(numbered, Component.literal("\n"));
    }
}
