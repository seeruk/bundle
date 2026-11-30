package dev.seeruk.bundle.discord;

import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.discord.config.DiscordConfig;
import dev.seeruk.bundle.discord.config.EventsConfig;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.Team;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class DiscordEventsGameTest {
    // The defaults, from the dist config
    private static final EventsConfig EVENTS = ModConfig.load(SeersDiscord.MOD_ID, DiscordConfig.CODEC)
        .discord().events();

    private static final int YELLOW = 0xFFFF55;
    private static final int GOLD = 0xFFAA00;

    @GameTest
    public void joiningIsSentWithThePlayersFace(GameTestHelper helper) {
        final var player = player(helper);

        final var message = DiscordRelay.joined(player, EVENTS).orElseThrow();
        final var embed = message.embeds().getFirst();

        // Sent as the webhook itself, rather than as the player
        helper.assertTrue(message.username() == null, "Should be sent as the webhook");
        helper.assertValueEqual(embed.getAuthor().getName(), name(player) + " joined the game", "line");
        helper.assertValueEqual(embed.getAuthor().getIconUrl(), DiscordRelay.avatarUrl(player.getUUID()), "face");
        helper.assertValueEqual(embed.getColorRaw(), YELLOW, "colour");
        helper.succeed();
    }

    @GameTest
    public void leavingIsSent(GameTestHelper helper) {
        final var player = player(helper);

        helper.assertValueEqual(line(DiscordRelay.left(player, EVENTS)), name(player) + " left the game", "line");
        helper.succeed();
    }

    @GameTest
    public void eventsThatAreTurnedOffAreNotSent(GameTestHelper helper) {
        final var player = player(helper);
        final var join = EVENTS.join();
        final var events = withJoin(new EventsConfig.EventFormat(false, join.format(), join.colour()));

        helper.assertValueEqual(DiscordRelay.joined(player, events), Optional.empty(), "message");
        helper.succeed();
    }

    @GameTest
    public void eventsWithNothingToShowAreNotSent(GameTestHelper helper) {
        final var player = player(helper);
        final var empty = new EventsConfig.EventFormat(true, new DiscordTemplate(""), EVENTS.join().colour());
        final var events = withJoin(empty);

        helper.assertValueEqual(DiscordRelay.joined(player, events), Optional.empty(), "message");
        helper.succeed();
    }

    @GameTest
    public void deathsAreSentWithTheGamesDeathMessage(GameTestHelper helper) {
        final var player = player(helper);
        final var death = Component.literal(name(player) + " was slain by Zombie");

        final var embed = DiscordRelay.died(player, death, EVENTS).orElseThrow().embeds().getFirst();

        helper.assertValueEqual(embed.getAuthor().getName(), name(player) + " was slain by Zombie", "line");
        helper.assertValueEqual(embed.getColorRaw(), 0xFF5555, "colour");
        helper.succeed();
    }

    @GameTest
    public void deathsHiddenByTheirTeamAreNotSent(GameTestHelper helper) {
        final var death = Component.literal("Died");

        for (final var hidden : List.of(Team.Visibility.NEVER, Team.Visibility.HIDE_FOR_OTHER_TEAMS)) {
            final var player = onTeam(helper, hidden);
            helper.assertValueEqual(DiscordRelay.died(player, death, EVENTS), Optional.empty(), hidden + " death");
        }
        helper.succeed();
    }

    @GameTest
    public void deathsShownOutsideTheirTeamAreSent(GameTestHelper helper) {
        // Shown to every other team, so most of the server sees it
        final var player = onTeam(helper, Team.Visibility.HIDE_FOR_OWN_TEAM);

        helper.assertTrue(DiscordRelay.died(player, Component.literal("Died"), EVENTS).isPresent(), "Should be sent");
        helper.succeed();
    }

    @GameTest
    public void advancementsAreSentWithTheGamesAnnouncementAndDescription(GameTestHelper helper) {
        final var player = player(helper);

        final var embed = advancement(helper, player, "story/mine_stone", EVENTS)
            .orElseThrow();

        helper.assertValueEqual(
            embed.getAuthor().getName(),
            name(player) + " has made the advancement [Stone Age]",
            "line"
        );
        helper.assertValueEqual(embed.getDescription(), "Mine Stone with your new Pickaxe", "description");
        helper.assertValueEqual(embed.getColorRaw(), 0x55FF55, "colour");
        helper.succeed();
    }

    @GameTest
    public void challengesUseTheChallengeColour(GameTestHelper helper) {
        final var player = player(helper);

        final var embed = advancement(helper, player, "adventure/sniper_duel", EVENTS)
            .orElseThrow();

        helper.assertValueEqual(embed.getColorRaw(), 0xAA00AA, "colour");
        helper.succeed();
    }

    @GameTest
    public void advancementDescriptionsAreEscaped(GameTestHelper helper) {
        // Player names in GameTests have an underscore, which Discord would read as italics
        final var player = player(helper);
        final var events = withDescription("${display_name}");

        final var embed = advancement(helper, player, "story/mine_stone", events)
            .orElseThrow();

        helper.assertValueEqual(embed.getDescription(), name(player).replace("_", "\\_"), "description");
        helper.succeed();
    }

    @GameTest
    public void advancementsWithoutADescriptionFormatHaveNoDescription(GameTestHelper helper) {
        final var player = player(helper);

        final var embed = advancement(helper, player, "story/mine_stone", withDescription(""))
            .orElseThrow();

        helper.assertTrue(embed.getDescription() == null, "Should have no description");
        helper.succeed();
    }

    @GameTest
    public void advancementsWithoutADisplayAreNotSent(GameTestHelper helper) {
        final var player = player(helper);

        // Recipe advancements have no display, so there's nothing to show
        final var recipe = holder(helper, "recipes/decorations/crafting_table");
        final var message = DiscordRelay.advancement(player, recipe, Component.literal("Unused"), EVENTS);

        helper.assertValueEqual(message, Optional.empty(), "message");
        helper.succeed();
    }

    @GameTest
    public void goingAfkAndComingBackAreSent(GameTestHelper helper) {
        final var player = player(helper);

        helper.assertValueEqual(line(DiscordRelay.afk(player, true, EVENTS)), name(player) + " is now AFK", "AFK");
        helper.assertValueEqual(
            line(DiscordRelay.afk(player, false, EVENTS)),
            name(player) + " is no longer AFK",
            "back"
        );
        helper.succeed();
    }

    @GameTest
    public void theServerStartingAndStoppingAreSentWithoutAFace(GameTestHelper helper) {
        final var started = DiscordRelay.serverStarted(EVENTS).orElseThrow().embeds().getFirst();
        final var stopped = DiscordRelay.serverStopped(EVENTS).orElseThrow().embeds().getFirst();

        helper.assertValueEqual(started.getAuthor().getName(), "🟢  The server has started", "started");
        helper.assertTrue(started.getAuthor().getIconUrl() == null, "Should have no face");
        helper.assertValueEqual(started.getColorRaw(), 0x55FF55, "started colour");
        helper.assertValueEqual(stopped.getAuthor().getName(), "🔴  The server has stopped", "stopped");
        helper.assertValueEqual(stopped.getColorRaw(), 0xFF5555, "stopped colour");
        helper.succeed();
    }

    @GameTest
    public void publishedIssuesAreSentWithTheirNumberAndTitle(GameTestHelper helper) {
        final var published = DiscordRelay.digestPublished(12, "The Daily Block", EVENTS).orElseThrow().embeds().getFirst();
        final var line = published.getAuthor().getName();

        helper.assertTrue(line.contains("#12"), "Issue number wasn't sent: " + line);
        helper.assertTrue(line.contains("The Daily Block"), "Title wasn't sent: " + line);
        helper.assertTrue(published.getAuthor().getIconUrl() == null, "Should have no face");
        helper.assertValueEqual(published.getColorRaw(), GOLD, "colour");
        helper.succeed();
    }

    @GameTest
    public void newLeadersAreSentWithTheirFace(GameTestHelper helper) {
        final var leader = UUID.randomUUID();

        final var embed = DiscordRelay.leadersChanged(leader, "Seer", "seer", "Sam", "Miner", EVENTS).orElseThrow();

        helper.assertValueEqual(embed.getAuthor().getName(), "Seer is now the top Miner!", "line");
        helper.assertValueEqual(embed.getAuthor().getIconUrl(), DiscordRelay.avatarUrl(leader), "face");
        helper.assertValueEqual(embed.getColorRaw(), GOLD, "colour");
        helper.succeed();
    }

    @GameTest
    public void newLeadersThatAreDisabledAreNotSent(GameTestHelper helper) {
        final var changed = EVENTS.leadersChanged();
        // A disabled event config:
        final var events = withLeadersChanged(new EventsConfig.EventFormat(false, changed.format(), changed.colour()));

        helper.assertValueEqual(
            DiscordRelay.leadersChanged(UUID.randomUUID(), "Seer", "seer", "Sam", "Miner", events),
            Optional.empty(),
            "embed"
        );
        helper.succeed();
    }

    @GameTest
    public void periodResultsAreOneEmbedWithALineForEachWinner(GameTestHelper helper) {
        final var winners = List.of(
            new DiscordRelay.LeadersWinner("Miner of the Month", "Seer", "seer", "1,234"),
            new DiscordRelay.LeadersWinner("Slayer of the Month", "Sam", "sam", "56")
        );

        final var messages = DiscordRelay.leadersPeriodEnded("monthly", winners, EVENTS);
        final var embed = messages.getFirst().embeds().getFirst();

        helper.assertValueEqual(messages.size(), 1, "messages");
        helper.assertValueEqual(messages.getFirst().embeds().size(), 1, "embeds");
        helper.assertValueEqual(embed.getAuthor().getName(), "🏆  The monthly leaders are in!", "line");
        helper.assertValueEqual(
            embed.getDescription(),
            "**Miner of the Month**: Seer (1,234)\n**Slayer of the Month**: Sam (56)",
            "description"
        );
        helper.assertTrue(embed.getAuthor().getIconUrl() == null, "Should have no face");
        helper.assertValueEqual(embed.getColorRaw(), GOLD, "colour");
        helper.succeed();
    }

    @GameTest
    public void periodResultsThatDontFitContinueInMoreEmbedsAndMessages(GameTestHelper helper) {
        // Each line is about 4,000 characters, so each needs its own embed, and two embeds that
        // long have more text than one message can
        final var winners = List.of(
            new DiscordRelay.LeadersWinner("x".repeat(4_000), "Seer", "seer", "1"),
            new DiscordRelay.LeadersWinner("y".repeat(4_000), "Sam", "sam", "2")
        );

        final var messages = DiscordRelay.leadersPeriodEnded("monthly", winners, EVENTS);

        helper.assertValueEqual(messages.size(), 2, "messages");
        helper.assertValueEqual(
            messages.stream().map(message -> message.embeds().getFirst().getAuthor().getName()).toList(),
            List.of("🏆  The monthly leaders are in!", "🏆  The monthly leaders are in! (cont.)"),
            "lines"
        );
        helper.succeed();
    }

    @GameTest
    public void periodResultLinesAreEscaped(GameTestHelper helper) {
        final var winners = List.of(new DiscordRelay.LeadersWinner("Miner", "a_b*c", "a_b", "1"));

        final var embed = DiscordRelay.leadersPeriodEnded("monthly", winners, EVENTS).getFirst().embeds().getFirst();

        helper.assertValueEqual(embed.getDescription(), "**Miner**: a\\_b\\*c (1)", "description");
        helper.succeed();
    }

    @GameTest
    public void resourceZoneResetsAreSentWithASummary(GameTestHelper helper) {
        final var reset = DiscordRelay.resourceZonesReset(
            Map.of(
                Level.OVERWORLD, Set.of(new ChunkPos(0, 0), new ChunkPos(1, 0)),
                Level.NETHER, Set.of(new ChunkPos(0, 0))
            ), EVENTS
        ).orElseThrow().embeds().getFirst();

        helper.assertValueEqual(
            reset.getAuthor().getName(),
            "♻️  Resource zones have been reset (2 chunks in Overworld, 1 chunk in The Nether)",
            "line"
        );
        helper.assertTrue(reset.getAuthor().getIconUrl() == null, "Should have no face");
        helper.assertValueEqual(reset.getColorRaw(), 0x55FF55, "colour");
        helper.succeed();
    }

    /**
     * Returns a player on a team of their own, with the given death message visibility.
     */
    private static ServerPlayer onTeam(GameTestHelper helper, Team.Visibility deathMessages) {
        final var player = player(helper);
        final var scoreboard = helper.getLevel().getServer().getScoreboard();
        final var team = scoreboard.addPlayerTeam(name(player));
        team.setDeathMessageVisibility(deathMessages);
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        return player;
    }

    private static String name(ServerPlayer player) {
        return player.getGameProfile().name();
    }

    private static String line(Optional<WebhookMessage> message) {
        return message.orElseThrow().embeds().getFirst().getAuthor().getName();
    }

    private static AdvancementHolder holder(GameTestHelper helper, String path) {
        return Objects.requireNonNull(
            helper.getLevel().getServer().getAdvancements().get(Identifier.withDefaultNamespace(path)),
            path
        );
    }

    /**
     * The advancement as it's sent, with the announcement the game would make for it.
     */
    private static Optional<MessageEmbed> advancement(
        GameTestHelper helper,
        ServerPlayer player,
        String path,
        EventsConfig events
    ) {
        final var holder = holder(helper, path);
        final var message = holder.value().display().orElseThrow().type().createAnnouncement(holder, player);
        return DiscordRelay.advancement(player, holder, message, events);
    }

    private static EventsConfig withJoin(EventsConfig.EventFormat join) {
        return new EventsConfig(
            join,
            EVENTS.quit(),
            EVENTS.death(),
            EVENTS.advancement(),
            EVENTS.afk(),
            EVENTS.afkReturn(),
            EVENTS.digestPublished(),
            EVENTS.leadersChanged(),
            EVENTS.leadersPeriodEnded(),
            EVENTS.resourceZonesReset(),
            EVENTS.serverStart(),
            EVENTS.serverStop()
        );
    }

    private static EventsConfig withLeadersChanged(EventsConfig.EventFormat leadersChanged) {
        return new EventsConfig(
            EVENTS.join(),
            EVENTS.quit(),
            EVENTS.death(),
            EVENTS.advancement(),
            EVENTS.afk(),
            EVENTS.afkReturn(),
            EVENTS.digestPublished(),
            leadersChanged,
            EVENTS.leadersPeriodEnded(),
            EVENTS.resourceZonesReset(),
            EVENTS.serverStart(),
            EVENTS.serverStop()
        );
    }

    private static EventsConfig withDescription(String descriptionFormat) {
        final var advancement = EVENTS.advancement();
        return new EventsConfig(
            EVENTS.join(),
            EVENTS.quit(),
            EVENTS.death(),
            new EventsConfig.AdvancementFormat(
                advancement.enabled(),
                advancement.format(),
                new DiscordTemplate(descriptionFormat),
                advancement.summaryFormat(),
                advancement.colour(),
                advancement.challengeColour()
            ),
            EVENTS.afk(),
            EVENTS.afkReturn(),
            EVENTS.digestPublished(),
            EVENTS.leadersChanged(),
            EVENTS.leadersPeriodEnded(),
            EVENTS.resourceZonesReset(),
            EVENTS.serverStart(),
            EVENTS.serverStop()
        );
    }
}
