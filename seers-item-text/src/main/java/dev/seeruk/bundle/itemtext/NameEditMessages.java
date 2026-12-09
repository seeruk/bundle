package dev.seeruk.bundle.itemtext;

import dev.seeruk.bundle.text.TextComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

/**
 * What to tell a player after they've edited their item's name.
 */
public final class NameEditMessages {
    private NameEditMessages() {}

    /**
     * The message for the result of editing the item's name, with its new name if it was edited.
     *
     * @param result   The result of editing the name.
     * @param stack    The item whose name was edited.
     * @param messages The config's messages about names.
     */
    public static Component of(NameEditResult result, ItemStack stack, ItemTextConfig.NameMessages messages) {
        return switch (result) {
            case NameEditResult.Edited _ -> messages.updated().format(Map.of("name", stack.getStyledHoverName()));
            case NameEditResult.BlankName _ -> messages.blank().format(Map.of());
            case NameEditResult.MaxLengthExceeded failure -> messages.tooLong().format(Map.of(
                "max_length", Component.literal(String.valueOf(failure.maxNameLength())),
                "length", Component.literal(String.valueOf(TextComponents.length(failure.name().getString())))
            ));
            case NameEditResult.TooManyMarks failure -> messages.tooManyAccents().format(Map.of(
                "max_accents", Component.literal(String.valueOf(failure.maxMarks()))
            ));
            case NameEditResult.NoCustomName _ -> messages.noCustomName().format(Map.of());
        };
    }
}
