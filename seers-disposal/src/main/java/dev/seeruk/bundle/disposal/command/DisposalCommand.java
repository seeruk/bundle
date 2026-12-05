package dev.seeruk.bundle.disposal.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.disposal.DisposalConfig;
import dev.seeruk.bundle.disposal.DisposalMenu;
import dev.seeruk.bundle.disposal.SeersDisposal;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.world.SimpleMenuProvider;

import java.util.Map;

import static dev.seeruk.bundle.core.command.CommandReplies.fail;

/**
 * {@code /disposal}: opens a disposal inventory for the calling player.
 */
public final class DisposalCommand {
    static final String NAME = "disposal";

    private DisposalCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, DisposalConfig config) {
        NamespacedCommands.register(
            dispatcher, SeersDisposal.MOD_ID, NAME,
            name -> Commands.literal(name).executes(CommandExecutors.logged(context -> open(context, config)))
        );
    }

    private static int open(
        CommandContext<CommandSourceStack> context,
        DisposalConfig config
    ) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        if (player.isSpectator()) {
            return fail(context.getSource(), config.messages().spectating().format(Map.of()));
        }

        player.openMenu(new SimpleMenuProvider(
            (id, inventory, owner) -> new DisposalMenu(id, inventory, config.messages()),
            config.title().format(Map.of())
        ));
        return 1;
    }
}
