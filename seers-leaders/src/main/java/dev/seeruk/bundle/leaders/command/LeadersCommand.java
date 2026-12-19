package dev.seeruk.bundle.leaders.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.leaders.LeaderMannequins;
import dev.seeruk.bundle.leaders.LeadersConfig;
import dev.seeruk.bundle.leaders.PlaceResult;
import dev.seeruk.bundle.leaders.RemoveResult;
import dev.seeruk.bundle.leaders.Seat;
import dev.seeruk.bundle.leaders.SeersLeaders;
import dev.seeruk.bundle.leaders.SetResult;
import dev.seeruk.bundle.text.TextParsers;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;

import java.util.function.Predicate;

import static dev.seeruk.bundle.core.command.CommandReplies.fail;
import static dev.seeruk.bundle.core.command.CommandReplies.succeed;

/**
 * {@code /leaders}: placing, changing, and removing leader mannequins.
 */
public final class LeadersCommand {
    static final String NAME = "leaders";

    private static final Predicate<CommandSourceStack> ADMIN = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);

    private LeadersCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, LeadersConfig config) {
        NamespacedCommands.register(
            dispatcher, SeersLeaders.MOD_ID, NAME, name -> Commands.literal(name)
                .requires(ADMIN)
                .then(Commands.literal("place")
                    .then(Commands.argument("category", StringArgument.word())
                        .suggests(categoryIds(config))
                        .executes(CommandExecutors.logged(context -> place(context, config, 1)))
                        .then(Commands.argument("rank", IntegerArgument.integer(1, Seat.MAX_RANK))
                            .executes(CommandExecutors.logged(context ->
                                place(context, config, IntegerArgument.getInteger(context, "rank")))))))
                .then(Commands.literal("set")
                    .then(Commands.argument("category", StringArgument.word())
                        .suggests(categoryIds(config))
                        .executes(CommandExecutors.logged(context -> set(context, config, 1)))
                        .then(Commands.argument("rank", IntegerArgument.integer(1, Seat.MAX_RANK))
                            .executes(CommandExecutors.logged(context ->
                                set(context, config, IntegerArgument.getInteger(context, "rank")))))))
                .then(Commands.literal("remove")
                    .executes(CommandExecutors.logged(LeadersCommand::remove)))
        );
    }

    // Suggests the IDs of the categories in the config
    private static SuggestionProvider<CommandSourceStack> categoryIds(LeadersConfig config) {
        return SuggestionProviders.serverOnly((_, _, builder) ->
            SuggestionContext.suggest(config.categories().stream().map(LeadersConfig.Category::id), builder)
        );
    }

    private static int place(CommandContext<CommandSourceStack> context, LeadersConfig config, int rank)
        throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var seat = new Seat(StringArgument.getString(context, "category"), rank);

        return switch (LeaderMannequins.place(player, config, seat)) {
            case PlaceResult.Placed _ -> succeed(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<green>Placed a leader mannequin for %s #%d</green>".formatted(seat.category(), seat.rank())
                )
            );
            case PlaceResult.UnknownCategory failure -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>There's no category called %s</red>".formatted(failure.category())
                )
            );
            case PlaceResult.NoBlockInSight _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>Look at the block to place the mannequin on</red>"
                )
            );
            case PlaceResult.Obstructed _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>There isn't room for a mannequin there</red>"
                )
            );
        };
    }

    private static int set(CommandContext<CommandSourceStack> context, LeadersConfig config, int rank)
        throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();
        final var seat = new Seat(StringArgument.getString(context, "category"), rank);

        return switch (LeaderMannequins.set(player, config, seat)) {
            case SetResult.Set set -> succeed(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<green>Changed the leader mannequin from %s #%d to %s #%d</green>".formatted(
                        set.before().category(),
                        set.before().rank(),
                        set.seat().category(),
                        set.seat().rank()
                    )
                )
            );
            case SetResult.UnknownCategory failure -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>There's no category called %s</red>".formatted(failure.category())
                )
            );
            case SetResult.NotLookingAtLeaderMannequin _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>Look at the leader mannequin to change</red>"
                )
            );
        };
    }

    private static int remove(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        final var player = context.getSource().getPlayerOrException();

        return switch (LeaderMannequins.remove(player)) {
            case RemoveResult.Removed removed -> succeed(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<green>Removed the leader mannequin for %s #%d</green>".formatted(
                        removed.seat().category(),
                        removed.seat().rank()
                    )
                )
            );
            case RemoveResult.NotLookingAtLeaderMannequin _ -> fail(
                context.getSource(), TextParsers.parseAsTrusted(
                    "<red>Look at the leader mannequin to remove</red>"
                )
            );
        };
    }
}
