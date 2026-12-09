package dev.seeruk.bundle.itemtext;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The outcome of trying to edit an item's lore.
 */
public sealed interface LoreEditResult {
    // Success cases

    /**
     * A {@link LoreEditResult} returned when the lore was successfully edited.
     *
     * @param original The original lore.
     * @param edited   The edited lore.
     */
    record Edited(List<Component> original, List<Component> edited) implements LoreEditResult {
        public Edited {
            // Ensure that the resulting lists are immutable
            original = List.copyOf(original);
            edited = List.copyOf(edited);
        }
    }

    // Failure cases
    sealed interface Failure extends LoreEditResult {}

    /**
     * A {@link Failure} returned when the resulting lore exceeds the maximum number of lines.
     *
     * @param maxLines       The maximum number of lines.
     * @param resultingLines The resulting number of lines.
     */
    record MaxLinesExceeded(int maxLines, int resultingLines) implements Failure {}

    /**
     * A {@link Failure} returned when the resulting lore has too many marks (e.g. accents) stacked
     * on one character.
     *
     * @param maxMarks The most marks one character can have.
     */
    record TooManyMarks(int maxMarks) implements Failure {}
}
