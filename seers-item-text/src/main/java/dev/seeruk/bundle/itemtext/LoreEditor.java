package dev.seeruk.bundle.itemtext;

import dev.seeruk.bundle.itemtext.api.ItemLoreEvents;
import dev.seeruk.bundle.text.TextComponents;
import dev.seeruk.bundle.text.TextParsers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Edits items' lore, firing {@link ItemLoreEvents#CHANGED} whenever it changes.
 */
public final class LoreEditor {
    public static final int MAX_LINES = 10;
    // Longer lines are wrapped when lore is written (see #parse)
    public static final int MAX_LINE_LENGTH = 60;

    private LoreEditor() {}

    /**
     * The item's lines of lore, or an empty list if it has none.
     */
    public static List<Component> lines(ItemStack stack) {
        return Optional.ofNullable(stack.get(DataComponents.LORE)).map(ItemLore::lines).orElse(List.of());
    }

    /**
     * Replaces all the lore with lines written as one piece of text (see {@link #parse}), and
     * remembers the text so it can be edited again as it was written.
     */
    public static LoreEditResult replace(Player player, ItemStack stack, String input) {
        final var lines = parse(input);
        if (lines.size() > MAX_LINES) {
            return new LoreEditResult.MaxLinesExceeded(MAX_LINES, lines.size());
        }

        if (lines.stream().anyMatch(line -> TextComponents.hasTooManyMarks(line.getString()))) {
            return new LoreEditResult.TooManyMarks(TextComponents.MAX_MARKS);
        }

        final var result = edit(player, stack, new LoreEditResult.Edited(lines(stack), lines));
        LoreInput.set(stack, input);
        return result;
    }

    /**
     * Turns one continuous piece of text into appropriately split lines of lore, after parsing.
     * It's important the parsing happens first, so formatting tags are applied across the whole
     * text (and not just per line). Text is wrapped as needed.
     */
    public static List<Component> parse(String input) {
        final var lines = new ArrayList<Component>();
        for (final var line : TextComponents.splitLines(TextParsers.parseAsUntrusted(input))) {
            lines.addAll(TextComponents.wrap(line, MAX_LINE_LENGTH));
        }

        while (!lines.isEmpty() && lines.getLast().getString().isBlank()) {
            lines.removeLast();
        }

        return lines;
    }

    /**
     * Removes all the lore, and the text it was written as (see {@link LoreInput}).
     */
    public static LoreEditResult remove(Player player, ItemStack stack) {
        final var result = edit(player, stack, new LoreEditResult.Edited(lines(stack), List.of()));
        LoreInput.clear(stack);
        return result;
    }

    private static LoreEditResult edit(Player player, ItemStack stack, LoreEditResult.Edited result) {
        // If the lore hasn't changed, we don't want to deny the edit, but we also don't want to do
        // things like fire events - we can just ignore it silently.
        if (!result.original().equals(result.edited())) {
            save(player, stack, result);
        }

        return result;
    }

    private static void save(Player player, ItemStack stack, LoreEditResult.Edited result) {
        final var lore = result.edited().isEmpty() ? ItemLore.EMPTY : new ItemLore(result.edited());

        stack.set(DataComponents.LORE, lore);
        ItemLoreEvents.CHANGED.invoker().onLoreChanged(player, stack, result.original(), result.edited());
    }
}
