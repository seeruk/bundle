package dev.seeruk.bundle.itemtext.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.itemtext.EditableItem;
import dev.seeruk.bundle.itemtext.ItemTextConfig;
import dev.seeruk.bundle.itemtext.NameEditMessages;
import dev.seeruk.bundle.itemtext.NameEditResult;
import dev.seeruk.bundle.itemtext.NameEditor;
import dev.seeruk.bundle.itemtext.SeersItemText;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.function.BiFunction;

import static dev.seeruk.bundle.core.command.CommandReplies.fail;
import static dev.seeruk.bundle.core.command.CommandReplies.succeed;

/**
 * {@code /itemname}: commands and subcommands for modifying item names.
 */
public final class ItemNameCommand {
    static final String NAME = "itemname";

    private ItemNameCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, ItemTextConfig.Messages messages) {
        NamespacedCommands.register(
            dispatcher, SeersItemText.MOD_ID, NAME, name -> Commands.literal(name)
                .then(Commands.literal("set")
                    .then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(CommandExecutors.logged(context -> set(context, messages)))))
                .then(Commands.literal("reset")
                    .executes(CommandExecutors.logged(context -> reset(context, messages))))
        );
    }

    private static int set(
        CommandContext<CommandSourceStack> context,
        ItemTextConfig.Messages messages
    ) throws CommandSyntaxException {
        final var name = StringArgumentType.getString(context, "name");
        return edit(context, messages, (player, stack) -> NameEditor.set(player, stack, name));
    }

    private static int reset(
        CommandContext<CommandSourceStack> context,
        ItemTextConfig.Messages messages
    ) throws CommandSyntaxException {
        return edit(context, messages, NameEditor::reset);
    }

    private static int edit(
        CommandContext<CommandSourceStack> context,
        ItemTextConfig.Messages messages,
        BiFunction<Player, ItemStack, NameEditResult> callback
    ) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var stack = EditableItem.inMainHand(player, messages, context.getSource()::sendFailure);
        if (stack.isEmpty()) {
            return 0;
        }

        final var result = callback.apply(player, stack.get());
        final var message = NameEditMessages.of(result, stack.get(), messages.name());
        if (result instanceof NameEditResult.Edited) {
            return succeed(context.getSource(), message);
        }

        return fail(context.getSource(), message);
    }
}
