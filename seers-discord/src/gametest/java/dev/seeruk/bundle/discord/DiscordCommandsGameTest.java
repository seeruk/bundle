package dev.seeruk.bundle.discord;

import dev.seeruk.bundle.discord.config.CommandsConfig;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import static dev.seeruk.bundle.core.testing.TestNames.rename;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class DiscordCommandsGameTest {
    private static final CommandsConfig ON = new CommandsConfig(
        false,
        new CommandsConfig.Command(true),
        new CommandsConfig.Command(true)
    );

    // For players whose time online isn't known
    private static final Function<ServerPlayer, Optional<Duration>> UNKNOWN = player -> Optional.empty();

    @GameTest
    public void playersAreListedAlphabeticallyWithAfkPlayersLast(GameTestHelper helper) {
        final var alex = named(helper, "alex");
        final var blake = named(helper, "blake");
        final var casey = named(helper, "casey");

        // Blake's AFK, so they're listed after Casey
        final var embed = DiscordCommands.players(List.of(casey, blake, alex), 20, player -> player == blake, UNKNOWN);
        final var lines = embed.getDescription().lines().toList();

        helper.assertValueEqual(embed.getTitle(), "3 of 20 players online", "title");
        helper.assertValueEqual(lines.size(), 3, "lines");
        helper.assertTrue(lines.get(0).contains(username(alex)), "Alex should be first: " + lines);
        helper.assertTrue(lines.get(1).contains(username(casey)), "Casey should be second: " + lines);
        helper.assertTrue(lines.get(2).contains(username(blake)), "Blake should be last, as AFK: " + lines);
        helper.succeed();
    }

    @GameTest
    public void playersShowsNameUsernameAfkAndTimeOnline(GameTestHelper helper) {
        final var nicknamed = named(helper, "nicknamed");
        rename(nicknamed.getUUID(), Component.literal("Nickname"));

        final var embed = DiscordCommands.players(
            List.of(nicknamed),
            20,
            player -> true,
            player -> Optional.of(Duration.ofHours(2).plusMinutes(5))
        );

        helper.assertValueEqual(
            embed.getDescription(),
            "- **Nickname** (" + username(nicknamed) + ") [AFK] · 2 hours, 5 minutes",
            "players"
        );
        helper.succeed();
    }

    @GameTest
    public void playersShowsOnlyTheNameWithoutUsernameAfkOrTimeOnline(GameTestHelper helper) {
        final var plain = named(helper, "plain");

        final var embed = DiscordCommands.players(List.of(plain), 20, player -> false, UNKNOWN);

        helper.assertValueEqual(embed.getDescription(), "- **" + username(plain) + "**", "players");
        helper.succeed();
    }

    @GameTest
    public void playersSaysWhenNobodyIsOnline(GameTestHelper helper) {
        final var embed = DiscordCommands.players(List.of(), 20, player -> false, UNKNOWN);

        helper.assertValueEqual(embed.getTitle(), "0 of 20 players online", "title");
        helper.assertValueEqual(embed.getDescription(), "Nobody's online", "players");
        helper.succeed();
    }

    @GameTest
    public void statusShowsUptimePlayersAndPerformance(GameTestHelper helper) {
        // There are no averages until the server's ticked a couple of times, which it may not have
        // if this runs as soon as the server starts, so it's checked again until there are
        helper.succeedWhen(() -> {
            final var embed = DiscordCommands.status(3, 20, Duration.ofHours(2).plusMinutes(5), 20);
            final var tps = field(embed, "TPS (1m, 5m, 15m)");

            helper.assertValueEqual(embed.getTitle(), "The server is online", "title");
            helper.assertValueEqual(field(embed, "Uptime"), "2 hours, 5 minutes", "uptime");
            helper.assertValueEqual(field(embed, "Players"), "3 of 20", "players");
            helper.assertValueEqual(tps.split(" / ").length, 3, "TPS averages");
            helper.assertFalse(tps.contains("-"), "Should have TPS averages");
            helper.assertFalse(field(embed, "MSPT (1m, 5m, 15m)").contains("-"), "Should have MSPT averages");
            // The GameTest server ticks as fast as it can, so this checks TPS is shown at most at
            // the target rate
            for (final var average : tps.split(" / ")) {
                helper.assertTrue(Double.parseDouble(average) <= 20, "TPS should be at most 20: " + average);
            }
        });
    }

    @GameTest
    public void commandsThatAreTurnedOffAreUnavailable(GameTestHelper helper) {
        final var off = new CommandsConfig(false, new CommandsConfig.Command(false), new CommandsConfig.Command(true));

        final var embed = DiscordCommands.reply(
            DiscordCommands.PLAYERS,
            helper.getLevel().getServer(),
            Duration.ZERO,
            player -> false,
            off
        );

        helper.assertValueEqual(embed.getDescription(), "That command isn't available.", "reply");
        helper.succeed();
    }

    @GameTest
    public void playerListIsTheSameAsPlayers(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();

        final var players = DiscordCommands.reply(DiscordCommands.PLAYERS, server, Duration.ZERO, player -> false, ON);
        final var playerList = DiscordCommands.reply(
            DiscordCommands.PLAYER_LIST,
            server,
            Duration.ZERO,
            player -> false,
            ON
        );

        helper.assertValueEqual(playerList.getTitle(), players.getTitle(), "title");
        helper.succeed();
    }

    private static ServerPlayer named(GameTestHelper helper, String name) {
        // Unique, as players share a server, but starting with the name, so they sort by it
        final var unique = name + "_" + UUID.randomUUID().toString().substring(0, 4);
        return player(helper, new NameAndId(UUID.randomUUID(), unique));
    }

    // The player's username, as it's escaped in Discord's Markdown
    private static String username(ServerPlayer player) {
        return player.getGameProfile().name().replace("_", "\\_");
    }

    private static String field(MessageEmbed embed, String name) {
        return embed.getFields().stream()
            .filter(field -> name.equals(field.getName()))
            .findFirst()
            .orElseThrow()
            .getValue();
    }
}
