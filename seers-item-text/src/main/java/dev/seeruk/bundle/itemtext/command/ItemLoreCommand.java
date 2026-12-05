package dev.seeruk.bundle.itemtext.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.itemtext.EditableItem;
import dev.seeruk.bundle.itemtext.ItemTextConfig;
import dev.seeruk.bundle.itemtext.LoreEditMessages;
import dev.seeruk.bundle.itemtext.LoreEditResult;
import dev.seeruk.bundle.itemtext.LoreEditor;
import dev.seeruk.bundle.itemtext.SeersItemText;
import dev.seeruk.bundle.itemtext.dialog.LoreDialog;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiFunction;

import static dev.seeruk.bundle.core.command.CommandReplies.fail;
import static dev.seeruk.bundle.core.command.CommandReplies.succeed;

/**
 * {@code /itemlore}: commands and subcommands for modifying item lore.
 */
public final class ItemLoreCommand {
    static final String NAME = "itemlore";

    private ItemLoreCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, ItemTextConfig config) {
        NamespacedCommands.register(
            dispatcher, SeersItemText.MOD_ID, NAME, name -> Commands.literal(name)
                .executes(CommandExecutors.logged(context -> openEditor(context, config)))
                .then(Commands.literal("edit")
                    .executes(CommandExecutors.logged(context -> openEditor(context, config))))
                .then(Commands.literal("remove")
                    .executes(CommandExecutors.logged(context -> remove(context, config.messages()))))
        );
    }

    private static int openEditor(
        CommandContext<CommandSourceStack> context,
        ItemTextConfig config
    ) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var stack = EditableItem.inMainHand(player, config.messages(), context.getSource()::sendFailure);
        if (stack.isEmpty()) {
            return 0;
        }

        LoreDialog.open(player, stack.get(), config.loreDialog());
        return 1;
    }

    private static int remove(
        CommandContext<CommandSourceStack> context,
        ItemTextConfig.Messages messages
    ) throws CommandSyntaxException {
        return edit(context, messages, LoreEditor::remove);
    }

    private static int edit(
        CommandContext<CommandSourceStack> context,
        ItemTextConfig.Messages messages,
        BiFunction<Player, ItemStack, LoreEditResult> callback
    ) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var stack = EditableItem.inMainHand(player, messages, context.getSource()::sendFailure);
        if (stack.isEmpty()) {
            return 0;
        }

        final var result = callback.apply(player, stack.get());
        final var message = LoreEditMessages.of(result, messages.lore());
        if (result instanceof LoreEditResult.Edited) {
            return succeed(context.getSource(), message);
        }

        return fail(context.getSource(), message);
    }
}
