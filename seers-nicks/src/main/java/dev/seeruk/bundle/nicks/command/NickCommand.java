package dev.seeruk.bundle.nicks.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.nicks.NickEditMessages;
import dev.seeruk.bundle.nicks.NickEditResult;
import dev.seeruk.bundle.nicks.Nickname;
import dev.seeruk.bundle.nicks.Nicknames;
import dev.seeruk.bundle.nicks.NicksConfig;
import dev.seeruk.bundle.nicks.SeersNicks;
import dev.seeruk.bundle.text.TextParsers;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.StringArgument;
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
    private static final Predicate<CommandSourceStack> ADMIN = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);

    private NickCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, NicksConfig.Messages messages) {
        NamespacedCommands.register(
            dispatcher, SeersNicks.MOD_ID, NAME, name -> Commands.literal(name)
                .then(Commands.literal("set")
                    .then(Commands.argument("nickname", StringArgument.greedyString())
                        .executes(CommandExecutors.logged(context -> set(context, messages)))))
                .then(Commands.literal("reset")
                    .executes(CommandExecutors.logged(context -> reset(context, messages))))
                .then(Commands.literal("player")
                    .requires(ADMIN)
                    .then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .then(Commands.literal("set")
                            .then(Commands.argument("nickname", StringArgument.greedyString())
                                .executes(CommandExecutors.logged(context -> setPlayer(context, messages)))))
                        .then(Commands.literal("reset")
                            .executes(CommandExecutors.logged(context -> resetPlayer(context, messages))))))
        );
    }

    private static int set(CommandContext<CommandSourceStack> context, NicksConfig.Messages messages)
        throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var input = StringArgument.getString(context, "nickname");
        final var trusted = ADMIN.test(context.getSource());
        final var target = new NameAndId(player.getUUID(), player.getGameProfile().name());

        final var result = Nicknames.set(context.getSource().getServer(), target, input, trusted);
        return reply(context.getSource(), result, NickEditMessages.of(result, messages));
    }

    private static int reset(CommandContext<CommandSourceStack> context, NicksConfig.Messages messages)
        throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var target = new NameAndId(player.getUUID(), player.getGameProfile().name());

        final var result = Nicknames.reset(context.getSource().getServer(), target);
        return reply(context.getSource(), result, NickEditMessages.of(result, messages));
    }

    private static int setPlayer(CommandContext<CommandSourceStack> context, NicksConfig.Messages messages)
        throws CommandSyntaxException {
        final var input = StringArgument.getString(context, "nickname");
        return forPlayer(
            context,
            messages,
            target -> Nicknames.set(context.getSource().getServer(), target, input, true)
        );
    }

    private static int resetPlayer(CommandContext<CommandSourceStack> context, NicksConfig.Messages messages)
        throws CommandSyntaxException {
        return forPlayer(context, messages, target -> Nicknames.reset(context.getSource().getServer(), target));
    }

    private static int forPlayer(
        CommandContext<CommandSourceStack> context,
        NicksConfig.Messages messages,
        Function<NameAndId, NickEditResult> edit
    ) throws CommandSyntaxException {
        final var targets = GameProfileArgument.getGameProfiles(context, "player");
        if (targets.size() != 1) {
            return fail(context.getSource(), TextParsers.parseAsTrusted("<red>Choose a single player</red>"));
        }

        final var target = targets.iterator().next();
        final var result = edit.apply(target);
        return reply(context.getSource(), result, playerMessage(result, target, messages));
    }

    // What an admin's told after editing another player's nickname. Only success and `NoNickname`
    // are worded for another player, and the rest are the config's messages.
    private static Component playerMessage(NickEditResult result, NameAndId target, NicksConfig.Messages messages) {
        return switch (result) {
            case NickEditResult.Edited edited -> edited.edited()
                .<Component>map(nickname -> Component.empty()
                    .append(Component.literal(target.name() + "'s nickname is now: ").withStyle(ChatFormatting.GREEN))
                    .append(Nickname.prefixed(nickname)))
                .orElseGet(() -> Component.literal(target.name() + "'s nickname has been reset")
                    .withStyle(ChatFormatting.GREEN));
            case NickEditResult.NoNickname _ -> Component.literal(target.name() + " doesn't have a nickname")
                .withStyle(ChatFormatting.RED);
            default -> NickEditMessages.of(result, messages);
        };
    }

    private static int reply(CommandSourceStack source, NickEditResult result, Component message) {
        return result instanceof NickEditResult.Edited ? succeed(source, message) : fail(source, message);
    }
}
