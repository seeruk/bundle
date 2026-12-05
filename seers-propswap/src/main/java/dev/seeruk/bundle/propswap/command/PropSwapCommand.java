package dev.seeruk.bundle.propswap.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.propswap.PropSwapConfig;
import dev.seeruk.bundle.propswap.PropSwapMode;
import dev.seeruk.bundle.propswap.SeersPropSwap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.Map;

import static dev.seeruk.bundle.core.command.CommandReplies.succeed;

/**
 * {@code /propswap}: toggles PropSwap for the player running it.
 */
public final class PropSwapCommand {
    static final String NAME = "propswap";

    private PropSwapCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, PropSwapConfig.Messages messages) {
        NamespacedCommands.register(
            dispatcher, SeersPropSwap.MOD_ID, NAME, name -> Commands.literal(name)
                .executes(CommandExecutors.logged(context -> toggle(context, messages)))
        );
    }

    private static int toggle(
        CommandContext<CommandSourceStack> context,
        PropSwapConfig.Messages messages
    ) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var enabled = PropSwapMode.toggle(player);

        final var message = enabled ? messages.enabled() : messages.disabled();
        return succeed(context.getSource(), message.format(Map.of()));
    }
}
