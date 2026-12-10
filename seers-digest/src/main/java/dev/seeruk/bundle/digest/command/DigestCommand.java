package dev.seeruk.bundle.digest.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.seeruk.bundle.core.command.CommandExecutors;
import dev.seeruk.bundle.core.command.NamespacedCommands;
import dev.seeruk.bundle.digest.Archive;
import dev.seeruk.bundle.digest.DigestConfig;
import dev.seeruk.bundle.digest.DistributionConfig;
import dev.seeruk.bundle.digest.DistributionConfig.Shop;
import dev.seeruk.bundle.digest.IssueSchedule;
import dev.seeruk.bundle.digest.IssueSummary;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.api.Issue;
import dev.seeruk.bundle.digest.book.BookConfig;
import dev.seeruk.bundle.digest.book.DigestBooks;
import dev.seeruk.bundle.digest.book.IssueDates;
import dev.seeruk.bundle.digest.lectern.DigestLecterns;
import dev.seeruk.bundle.digest.lectern.MarkResult;
import dev.seeruk.bundle.digest.lectern.UnmarkResult;
import dev.seeruk.bundle.digest.shop.AddResult;
import dev.seeruk.bundle.digest.shop.DigestShops;
import dev.seeruk.bundle.digest.shop.RemoveResult;
import dev.seeruk.bundle.text.TextParsers;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;

import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static dev.seeruk.bundle.core.command.CommandReplies.fail;
import static dev.seeruk.bundle.core.command.CommandReplies.succeed;
import static dev.seeruk.bundle.core.command.CommandReplies.succeedAndBroadcast;

/**
 * {@code /digest}: managing the digest's issues, lecterns, and shops.
 */
public final class DigestCommand {
    static final String NAME = "digest";

    // How many issues `list` shows at once
    static final int PAGE_SIZE = 10;

    private static final Predicate<CommandSourceStack> ADMIN = Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS);

    private DigestCommand() {}

    public static void register(
        CommandDispatcher<CommandSourceStack> dispatcher,
        DigestConfig config,
        BookConfig book,
        DistributionConfig distribution,
        IssueSchedule schedule,
        Clock clock
    ) {
        NamespacedCommands.register(
            dispatcher, SeersDigest.MOD_ID, NAME, name -> Commands.literal(name)
                .requires(ADMIN)
                .then(Commands.literal("publish")
                    .executes(CommandExecutors.logged(context -> publish(context, schedule))))
                .then(Commands.literal("list")
                    .executes(CommandExecutors.logged(context -> list(context, 1, clock)))
                    .then(Commands.argument("page", IntegerArgument.integer(1))
                        .executes(CommandExecutors.logged(context -> list(
                            context,
                            IntegerArgument.getInteger(context, "page"),
                            clock
                        )))))
                .then(Commands.literal("book")
                    .executes(CommandExecutors.logged(context -> givePreview(context, config, book, schedule)))
                    .then(Commands.argument("number", IntegerArgument.integer(1))
                        .executes(CommandExecutors.logged(context -> giveIssue(
                            context,
                            IntegerArgument.getInteger(context, "number")
                        )))))
                .then(Commands.literal("lectern")
                    .then(Commands.literal("add")
                        .executes(CommandExecutors.logged(context -> markLectern(context, book))))
                    .then(Commands.literal("remove")
                        .executes(CommandExecutors.logged(DigestCommand::unmarkLectern))))
                .then(Commands.literal("shop")
                    .then(Commands.literal("add")
                        .then(Commands.argument("id", StringArgument.word())
                            .suggests(shopIds(distribution))
                            .executes(CommandExecutors.logged(context -> addShop(context, distribution)))))
                    .then(Commands.literal("remove")
                        .executes(CommandExecutors.logged(DigestCommand::removeShop))))
        );
    }

    // Suggests the IDs of the shops in the config
    private static SuggestionProvider<CommandSourceStack> shopIds(DistributionConfig distribution) {
        return SuggestionProviders.serverOnly((_, _, builder) ->
            SuggestionContext.suggest(distribution.shops().stream().map(Shop::id), builder)
        );
    }

    private static int publish(CommandContext<CommandSourceStack> context, IssueSchedule schedule) {
        final var source = context.getSource();
        final var published = schedule.publishNow(source.getServer());
        return published
            .map(issue -> succeedAndBroadcast(
                source, TextParsers.parseAsTrusted(
                    "<green>Published issue #%d</green>".formatted(issue.number())
                )
            ))
            .orElseGet(() -> succeedAndBroadcast(
                source, TextParsers.parseAsTrusted(
                    "<yellow>Nobody's been active since the last issue, so there's nothing to publish</yellow>"
                )
            ));
    }

    // Gives the player running it the numbered issue's book, as it was published
    private static int giveIssue(CommandContext<CommandSourceStack> context, int number) throws CommandSyntaxException {
        final var source = context.getSource();
        final var player = source.getPlayerOrException();
        if (!Archive.exists(source.getServer(), number)) {
            return fail(source, TextParsers.parseAsTrusted("<red>There's no issue #%d</red>".formatted(number)));
        }

        final var copy = DigestBooks.copy(source.getServer(), number);
        if (copy.isEmpty()) {
            return fail(
                source, TextParsers.parseAsTrusted(
                    "<red>Issue #%d's book is missing, so it'll be laid out again when the server next starts</red>"
                        .formatted(number)
                )
            );
        }

        give(player, copy.get());
        return succeed(source, TextParsers.parseAsTrusted("<green>Gave you issue #%d</green>".formatted(number)));
    }

    // Gives the player running it the upcoming issue's book, as it would be published now
    private static int givePreview(
        CommandContext<CommandSourceStack> context,
        DigestConfig config,
        BookConfig book,
        IssueSchedule schedule
    )
        throws CommandSyntaxException {
        final var source = context.getSource();
        final var player = source.getPlayerOrException();
        final var upcoming = schedule.upcoming(source.getServer());
        if (upcoming.isEmpty()) {
            return succeed(
                source, TextParsers.parseAsTrusted(
                    "<yellow>Nobody's been active since the last issue, so there's nothing to preview</yellow>"
                )
            );
        }

        give(player, DigestBooks.preview(source.getServer(), config, book, upcoming.get()));
        return succeed(
            source, TextParsers.parseAsTrusted(
                "<green>Gave you a preview of issue #%d, as it would be if it were published now</green>"
                    .formatted(upcoming.get().number())
            )
        );
    }

    // Dropped at their feet if their inventory is full
    private static void give(ServerPlayer player, ItemStack stack) {
        player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }

    private static int markLectern(CommandContext<CommandSourceStack> context, BookConfig book)
        throws CommandSyntaxException {
        final var source = context.getSource();

        return switch (DigestLecterns.mark(source.getPlayerOrException(), book)) {
            case MarkResult.Marked _ -> succeed(
                source, TextParsers.parseAsTrusted("<green>The lectern now shows the latest issue</green>")
            );
            case MarkResult.NotLookingAtLectern _ -> fail(
                source, TextParsers.parseAsTrusted("<red>Look at the lectern to show issues on</red>")
            );
            case MarkResult.AlreadyMarked _ -> fail(
                source, TextParsers.parseAsTrusted("<red>The lectern already shows the latest issue</red>")
            );
            case MarkResult.HasBook _ -> fail(
                source, TextParsers.parseAsTrusted("<red>Take the book off the lectern first</red>")
            );
        };
    }

    private static int unmarkLectern(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        final var source = context.getSource();

        return switch (DigestLecterns.unmark(source.getPlayerOrException())) {
            case UnmarkResult.Unmarked _ -> succeed(
                source, TextParsers.parseAsTrusted("<green>The lectern no longer shows issues</green>")
            );
            case UnmarkResult.NotLookingAtDigestLectern _ -> fail(
                source, TextParsers.parseAsTrusted("<red>Look at the lectern that shows issues</red>")
            );
        };
    }

    private static int addShop(CommandContext<CommandSourceStack> context, DistributionConfig distribution)
        throws CommandSyntaxException {
        final var source = context.getSource();
        final var id = StringArgument.getString(context, "id");

        return switch (DigestShops.add(source.getPlayerOrException(), distribution, id)) {
            case AddResult.Added _ -> succeed(
                source, TextParsers.parseAsTrusted("<green>The villager now sells issues for %s</green>".formatted(id))
            );
            case AddResult.UnknownShop _ -> fail(
                source, TextParsers.parseAsTrusted("<red>There's no shop called %s</red>".formatted(id))
            );
            case AddResult.NotLookingAtVillager _ -> fail(
                source, TextParsers.parseAsTrusted("<red>Look at the villager to sell issues</red>")
            );
            case AddResult.Baby _ -> fail(
                source, TextParsers.parseAsTrusted("<red>Babies can't have jobs</red>")
            );
        };
    }

    private static int removeShop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        final var source = context.getSource();

        return switch (DigestShops.remove(source.getPlayerOrException())) {
            case RemoveResult.Removed _ -> succeed(
                source, TextParsers.parseAsTrusted("<green>The villager no longer sells issues</green>")
            );
            case RemoveResult.NotLookingAtShopVillager _ -> fail(
                source, TextParsers.parseAsTrusted("<red>Look at the villager that sells issues</red>")
            );
        };
    }

    // Lists a page of issues, newest first, so the first page has the latest
    private static int list(CommandContext<CommandSourceStack> context, int page, Clock clock) {
        final var source = context.getSource();
        final var issues = Archive.summaries(source.getServer());
        if (issues.isEmpty()) {
            return succeed(source, TextParsers.parseAsTrusted("<yellow>No issues have been published yet</yellow>"));
        }

        final var pages = Math.ceilDiv(issues.size(), PAGE_SIZE);
        if (page > pages) {
            return fail(source, TextParsers.parseAsTrusted(
                "<red>There's no page %d, the last is page %d</red>".formatted(page, pages)
            ));
        }

        final var lines = page(issues, page).stream()
            .map(issue -> describe(issue, clock.getZone()))
            .collect(Collectors.joining("\n"));
        return succeed(source, TextParsers.parseAsTrusted(lines + pageFooter(page, pages)));
    }

    /**
     * The issues on a page of {@code list}, newest first.
     *
     * @param issues Every issue, oldest first.
     * @param page   The page, from 1, which must have issues on it.
     */
    static List<IssueSummary> page(List<IssueSummary> issues, int page) {
        final var newestFirst = issues.reversed();
        final var from = (page - 1) * PAGE_SIZE;
        return newestFirst.subList(from, Math.min(from + PAGE_SIZE, newestFirst.size()));
    }

    // e.g. "Page 1 of 3 [Next]", with a link to the next page, or nothing if there's only one
    private static String pageFooter(int page, int pages) {
        if (pages == 1) {
            return "";
        }

        final var footer = "\n<gray>Page %d of %d</gray>".formatted(page, pages);
        if (page == pages) {
            return footer;
        }
        return footer + " <aqua><click:run_command:'/%s list %d'>[Next]</click></aqua>".formatted(NAME, page + 1);
    }

    // e.g. "#3: 16 to 23 Nov 2026, 12 players (2 new)"
    static String describe(IssueSummary issue, ZoneId zone) {
        return "<gold>#%d</gold>: %s, %d %s (%d new)".formatted(
            issue.number(),
            IssueDates.between(issue.started(), issue.ended(), zone),
            issue.activePlayers(),
            issue.activePlayers() == 1 ? "player" : "players",
            issue.newPlayers()
        );
    }
}
