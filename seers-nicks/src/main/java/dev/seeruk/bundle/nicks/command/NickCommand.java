package dev.seeruk.bundle.nicks.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.nicks.NickEditResult;
import dev.seeruk.bundle.nicks.Nickname;
import dev.seeruk.bundle.nicks.Nicknames;
import dev.seeruk.bundle.nicks.SeersNicks;
import dev.seeruk.bundle.text.TextComponents;
import dev.seeruk.bundle.text.TextParsers;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.NameAndId;

import java.util.function.Function;
import java.util.function.Predicate;

import static dev.seeruk.bundle.core.command.CommandReplies.fail;
import static dev.seeruk.bundle.core.command.CommandReplies.succeed;

/**
 * {@code /nick}: commands for players to change their own nickname, and admins anyone's.
 */
public final class NickCommand {
    static final String NAME = "nick";

    // Admins can change anyone's nickname, and use any formatting
    private static final Predicate<CommandSourceStack> ADMIN = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);

    private NickCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        NamespacedCommands.register(
            dispatcher, SeersNicks.MOD_ID, NAME, name -> Commands.literal(name)
                .then(Commands.literal("set")
                    .then(Commands.argument("nickname", StringArgumentType.greedyString())
                        .executes(CommandExecutors.logged(NickCommand::set))))
                .then(Commands.literal("reset")
                    .executes(CommandExecutors.logged(NickCommand::reset)))
                .then(Commands.literal("player")
                    .requires(ADMIN)
                    .then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .then(Commands.literal("set")
                            .then(Commands.argument("nickname", StringArgumentType.greedyString())
                                .executes(CommandExecutors.logged(NickCommand::setPlayer))))
                        .then(Commands.literal("reset")
                            .executes(CommandExecutors.logged(NickCommand::resetPlayer)))))
        );
    }

    private static int set(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var input = StringArgumentType.getString(context, "nickname");
        final var trusted = ADMIN.test(context.getSource());
        final var target = new NameAndId(player.getUUID(), player.getGameProfile().name());

        return feedback(context, Nicknames.set(context.getSource().getServer(), target, input, trusted), target, true);
    }

    private static int reset(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var target = new NameAndId(player.getUUID(), player.getGameProfile().name());

        return feedback(context, Nicknames.reset(context.getSource().getServer(), target), target, true);
    }

    private static int setPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        final var input = StringArgumentType.getString(context, "nickname");
        return forPlayer(context, target -> Nicknames.set(context.getSource().getServer(), target, input, true));
    }

    private static int resetPlayer(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return forPlayer(context, target -> Nicknames.reset(context.getSource().getServer(), target));
    }

    private static int forPlayer(
        CommandContext<CommandSourceStack> context,
        Function<NameAndId, NickEditResult> edit
    ) throws CommandSyntaxException {
        final var targets = GameProfileArgument.getGameProfiles(context, "player");
        if (targets.size() != 1) {
            return fail(context.getSource(), TextParsers.parseAsTrusted("<red>Choose a single player</red>"));
        }

        final var target = targets.iterator().next();
        return feedback(context, edit.apply(target), target, false);
    }

    private static int feedback(CommandContext<CommandSourceStack> context, NickEditResult result, NameAndId target, boolean own) {
        return switch (result) {
            case NickEditResult.Edited edited -> {
                final var whose = own ? "Your nickname" : target.name() + "'s nickname";
                final Component message = edited.edited()
                    .<Component>map(nickname -> Component.empty()
                        .append(TextParsers.parseAsTrusted("<green>" + whose + " is now:</green> "))
                        .append(Nickname.PREFIX)
                        .append(nickname))
                    .orElseGet(() -> TextParsers.parseAsTrusted("<green>" + whose + " has been reset</green>"));

                yield succeed(context.getSource(), message);
            }
            case NickEditResult.BlankName _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>Nicknames can't be blank</red>"
                )
            );
            case NickEditResult.SurroundingWhitespace _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>Nicknames can't start or end with spaces</red>"
                )
            );
            case NickEditResult.InvisibleCharacters _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>Nicknames can't have invisible characters in them, e.g. zero-width spaces</red>"
                )
            );
            case NickEditResult.MaxLengthExceeded failure -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>Nicknames can't be longer than %d characters (yours is %d)</red>".formatted(
                        failure.maxNameLength(),
                        TextComponents.length(failure.name().getString())
                    )
                )
            );
            case NickEditResult.UsernameTaken _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>That's another player's username</red>"
                )
            );
            case NickEditResult.NicknameTaken _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>That's another player's nickname</red>"
                )
            );
            case NickEditResult.NoNickname _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>" + (own ? "You don't" : target.name() + " doesn't") + " have a nickname</red>"
                )
            );
        };
    }
}
