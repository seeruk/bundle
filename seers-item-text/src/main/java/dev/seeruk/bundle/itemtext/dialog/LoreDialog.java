package dev.seeruk.bundle.itemtext.dialog;

import dev.seeruk.bundle.itemtext.EditableItem;
import dev.seeruk.bundle.itemtext.ItemTextConfig;
import dev.seeruk.bundle.itemtext.LoreEditMessages;
import dev.seeruk.bundle.itemtext.LoreEditResult;
import dev.seeruk.bundle.itemtext.LoreEditor;
import dev.seeruk.bundle.itemtext.LoreInput;
import dev.seeruk.bundle.itemtext.SeersItemText;
import dev.seeruk.bundle.text.TextComponents;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * A dialog for writing an item's whole lore in one go, as one piece of text.
 */
public final class LoreDialog {
    public static final Identifier SAVE_ACTION = SeersItemText.id("edit_lore");

    static final String INPUT = "lore";
    static final int MAX_INPUT_LENGTH = 2048;

    private static final int WIDTH = 300;
    // Fits 15 lines of text, the same way Vanilla sizes a box for a number of lines
    private static final int HEIGHT = 9 * 15 + 8;

    private LoreDialog() {}

    /**
     * Opens this dialog for the given item, filled with the text its lore was last written with,
     * or its plain text if that's not available.
     *
     * @param player The player opening the dialog.
     * @param stack  The item that's being edited.
     * @param text   The config's text for the dialog.
     */
    public static void open(ServerPlayer player, ItemStack stack, ItemTextConfig.LoreDialogText text) {
        final var input = LoreInput.get(stack);
        if (input.isPresent()) {
            open(player, input.get(), Optional.empty(), text);
            return;
        }

        // If grabbing the previous raw input above didn't work, fall back to the plain text.
        final var lines = LoreEditor.lines(stack);
        final var plain = lines.stream()
            .map(Component::getString)
            .collect(Collectors.joining("\n"));

        if (lines.isEmpty()) {
            open(player, plain, Optional.empty(), text);
            return;
        }

        open(player, plain, Optional.of(text.notAsWritten().format(Map.of())), text);
    }

    /**
     * @param player  The player to open the dialog for.
     * @param input   The text to fill the dialog's box with.
     * @param message Shown above the box, e.g. what went wrong when saving.
     * @param text    The config's text for the dialog.
     */
    private static void open(
        ServerPlayer player,
        String input,
        Optional<Component> message,
        ItemTextConfig.LoreDialogText text
    ) {
        player.openDialog(Holder.direct(create(input, message, text)));
    }

    /**
     * Saves the lore the player wrote to the item in their main hand, or reopens the dialog with
     * what went wrong, retaining what they wrote so they can try again. A payload without the lore
     * (which only a modified client can send) is ignored.
     *
     * @param player  The player who pressed Save.
     * @param payload The dialog's values, sent by the player's client.
     * @param config  The mod's config.
     */
    public static void save(ServerPlayer player, CompoundTag payload, ItemTextConfig config) {
        final var sent = payload.getString(INPUT);
        if (sent.isEmpty()) {
            return;
        }

        final var messages = config.messages();
        final var stack = EditableItem.inMainHand(player, messages, player::sendSystemMessage);
        if (stack.isEmpty()) {
            return;
        }

        final var input = sent.get();
        if (input.length() > MAX_INPUT_LENGTH) {
            final var tooLong = messages.lore().tooLong().format(Map.of(
                "max_length", Component.literal(String.valueOf(MAX_INPUT_LENGTH))
            ));
            open(player, input, Optional.of(tooLong), config.loreDialog());
            return;
        }

        final var result = LoreEditor.replace(player, stack.get(), input);
        final var message = LoreEditMessages.of(result, messages.lore());
        if (result instanceof LoreEditResult.Edited) {
            player.sendSystemMessage(message);
        } else {
            open(player, input, Optional.of(message), config.loreDialog());
        }
    }

    /**
     * Builds the dialog, component-by-component.
     *
     * @param input   The text to fill the dialog's box with. Cut down to {@link #MAX_INPUT_LENGTH}
     *                if needed, as the client refuses longer text.
     * @param message Shown above the box, e.g. what went wrong when saving.
     * @param text    The config's text for the dialog.
     */
    static Dialog create(String input, Optional<Component> message, ItemTextConfig.LoreDialogText text) {
        final var body = new ArrayList<DialogBody>();
        message.ifPresent(m -> body.add(new PlainMessage(m, WIDTH)));
        body.add(new PlainMessage(text.hint().format(Map.of()), WIDTH));

        final var initial = TextComponents.truncate(input, MAX_INPUT_LENGTH);
        final var box = new Input(
            INPUT, new TextInput(
            WIDTH,
            text.input().format(Map.of()),
            false,
            initial,
            MAX_INPUT_LENGTH,
            // A height, not a line limit, as the client counts wrapped lines towards a limit, and
            // won't fill the box with text over it
            Optional.of(new TextInput.MultilineOptions(Optional.empty(), Optional.of(HEIGHT)))
        )
        );

        return new ConfirmationDialog(
            new CommonDialogData(
                text.title().format(Map.of()),
                Optional.empty(),
                true,
                false,
                DialogAction.CLOSE,
                List.copyOf(body),
                List.of(box)
            ),
            new ActionButton(
                new CommonButtonData(text.save().format(Map.of()), Optional.empty(), CommonButtonData.DEFAULT_WIDTH),
                Optional.of(new CustomAll(SAVE_ACTION, Optional.empty()))
            ),
            new ActionButton(
                new CommonButtonData(CommonComponents.GUI_CANCEL, Optional.empty(), CommonButtonData.DEFAULT_WIDTH),
                Optional.empty()
            )
        );
    }
}
