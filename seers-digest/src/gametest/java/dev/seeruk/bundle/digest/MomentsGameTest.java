package dev.seeruk.bundle.digest;

import dev.seeruk.bundle.core.names.PlayerSelection;
import dev.seeruk.bundle.digest.api.Issue;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.Team;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Clock;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class MomentsGameTest {
    // Moments and firsts are shared by every test on the server, so each test only checks its own
    // players, reads its moments in the same tick it records them (so no issue another test starts
    // can forget them first), and uses a cause of death or advancement no other test uses, as
    // firsts are only ever firsts once.

    private static void kill(GameTestHelper helper, ServerPlayer player, DamageSource source) {
        player.hurtServer(helper.getLevel(), source, Float.MAX_VALUE);
    }

    private static AdvancementHolder advancement(GameTestHelper helper, String path) {
        return Objects.requireNonNull(
            helper.getLevel().getServer().getAdvancements().get(Identifier.withDefaultNamespace(path)),
            path
        );
    }

    private static void award(GameTestHelper helper, ServerPlayer player, String path) {
        final var advancement = advancement(helper, path);
        advancement.value().criteria().keySet().forEach(criterion -> player.getAdvancements().award(
            advancement,
            criterion
        ));
    }

    private static List<Issue.Death> deathsOf(Issue.Moments moments, ServerPlayer player) {
        return moments.deaths().stream().filter(death -> death.player().equals(player.getUUID())).toList();
    }

    private static List<String> firstsOf(Issue.Moments moments, ServerPlayer player) {
        return moments.firsts().stream().filter(first -> first.player().equals(player.getUUID())).map(Issue.First::what).toList();
    }

    @GameTest
    public void deathsAreRecordedWithTheirCauseAndKiller(GameTestHelper helper) {
        final var player = player(helper);
        final var zombie = EntityTypes.ZOMBIE.create(helper.getLevel(), EntitySpawnReason.COMMAND);

        kill(helper, player, helper.getLevel().damageSources().mobAttack(zombie));
        final var moments = Moments.pending(helper.getLevel().getServer());

        helper.assertValueEqual(
            deathsOf(moments, player).stream().map(death -> List.of(death.cause(), death.killer())).toList(),
            List.of(List.of("minecraft:mob_attack", Optional.of("minecraft:zombie"))),
            "deaths"
        );
        // Nobody else in these tests is killed by a zombie. Its cause is new too, but a death is
        // only one first, and its killer comes first.
        helper.assertValueEqual(firstsOf(moments, player), List.of("killer:minecraft:zombie"), "firsts");
        helper.succeed();
    }

    @GameTest
    public void deathsAreRecordedWithTheirMessageNamingPlayersByUuid(GameTestHelper helper) {
        final var player = player(helper);
        final var killer = player(helper);

        kill(helper, player, helper.getLevel().damageSources().playerAttack(killer));
        final var deaths = deathsOf(Moments.pending(helper.getLevel().getServer()), player);

        helper.assertValueEqual(deaths.size(), 1, "deaths");
        helper.assertValueEqual(deaths.getFirst().killerPlayer(), Optional.of(killer.getUUID()), "killer player");
        helper.assertValueEqual(
            deaths.getFirst().message(),
            new Issue.DeathMessage(
                "death.attack.player",
                List.of(
                    new Issue.DeathMessage.Arg.Player(player.getUUID()),
                    new Issue.DeathMessage.Arg.Player(killer.getUUID())
                )
            ),
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void deathsAreNotRecordedWithDeathMessagesOff(GameTestHelper helper) {
        final var player = player(helper);
        final var rules = helper.getLevel().getGameRules();
        final var server = helper.getLevel().getServer();

        rules.set(GameRules.SHOW_DEATH_MESSAGES, false, server);
        try {
            kill(helper, player, helper.getLevel().damageSources().cactus());
        } finally {
            rules.set(GameRules.SHOW_DEATH_MESSAGES, true, server);
        }

        helper.assertValueEqual(deathsOf(Moments.pending(server), player), List.of(), "deaths");
        helper.succeed();
    }

    @GameTest
    public void onlyRecordsDeathsWhoseMessageEveryoneSees(GameTestHelper helper) {
        final var level = helper.getLevel();
        final var scoreboard = level.getScoreboard();
        final var team = scoreboard.addPlayerTeam("death-visibility");
        final var victims = new EnumMap<Team.Visibility, ServerPlayer>(Team.Visibility.class);

        // Every victim joins first, as joining can start a new issue, which forgets pending moments
        for (final var visibility : Team.Visibility.values()) {
            victims.put(visibility, player(helper));
        }

        try {
            for (final var visibility : Team.Visibility.values()) {
                team.setDeathMessageVisibility(visibility);
                final var victim = victims.get(visibility);
                scoreboard.addPlayerToTeam(victim.getScoreboardName(), team);
                kill(helper, victim, level.damageSources().cactus());
            }
        } finally {
            scoreboard.removePlayerTeam(team);
        }

        final var moments = Moments.pending(level.getServer());
        victims.forEach((visibility, victim) -> helper.assertValueEqual(
            deathsOf(moments, victim).size(),
            visibility == Team.Visibility.ALWAYS ? 1 : 0,
            visibility + " deaths"
        ));
        helper.succeed();
    }

    @GameTest
    public void privateDeathStillCountsAsTheFirstOfItsCause(GameTestHelper helper) {
        final var privatePlayer = player(helper);
        final var publicPlayer = player(helper);
        final var level = helper.getLevel();
        final var scoreboard = level.getScoreboard();
        final var team = scoreboard.addPlayerTeam("private-deaths");
        team.setDeathMessageVisibility(Team.Visibility.NEVER);
        scoreboard.addPlayerToTeam(privatePlayer.getScoreboardName(), team);

        try {
            kill(helper, privatePlayer, level.damageSources().dryOut());
            kill(helper, publicPlayer, level.damageSources().dryOut());
        } finally {
            scoreboard.removePlayerTeam(team);
        }

        final var moments = Moments.pending(level.getServer());
        helper.assertValueEqual(deathsOf(moments, privatePlayer), List.of(), "private death");
        helper.assertValueEqual(firstsOf(moments, privatePlayer), List.of(), "private firsts");
        helper.assertValueEqual(deathsOf(moments, publicPlayer).size(), 1, "public death");
        helper.assertValueEqual(firstsOf(moments, publicPlayer), List.of(), "public firsts");
        helper.succeed();
    }

    @GameTest
    public void deathsAfterBeingHurtAreCreditedToWhoeverHurtThem(GameTestHelper helper) {
        final var player = player(helper);
        final var skeleton = EntityTypes.SKELETON.create(helper.getLevel(), EntitySpawnReason.COMMAND);

        // Knocked off a cliff by a skeleton, rather than killed by its arrow
        player.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(skeleton), 1);
        kill(helper, player, helper.getLevel().damageSources().fall());
        final var moments = Moments.pending(helper.getLevel().getServer());

        helper.assertValueEqual(
            deathsOf(moments, player).stream().map(Issue.Death::killer).toList(),
            List.of(Optional.of("minecraft:skeleton")),
            "killers"
        );
        helper.succeed();
    }

    @GameTest
    public void aDeathWithAnExistingKillerButNewCauseIsAFirst(GameTestHelper helper) {
        final var first = player(helper);
        final var second = player(helper);
        final var third = player(helper);
        final var spider = EntityTypes.SPIDER.create(helper.getLevel(), EntitySpawnReason.COMMAND);

        // Nobody else in these tests is killed by a spider
        kill(helper, first, helper.getLevel().damageSources().mobAttack(spider));
        second.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(spider), 1);
        kill(helper, second, helper.getLevel().damageSources().fall());
        kill(helper, third, helper.getLevel().damageSources().mobAttack(spider));
        final var moments = Moments.pending(helper.getLevel().getServer());

        helper.assertValueEqual(firstsOf(moments, first), List.of("killer:minecraft:spider"), "first's firsts");
        helper.assertValueEqual(
            firstsOf(moments, second),
            List.of("killer_cause:minecraft:fall/minecraft:spider"),
            "second's firsts"
        );
        helper.assertValueEqual(firstsOf(moments, third), List.of(), "third's firsts");
        helper.succeed();
    }

    @GameTest
    public void onlyTheFirstDeathOfACauseIsAFirst(GameTestHelper helper) {
        final var first = player(helper);
        final var second = player(helper);

        kill(helper, first, helper.getLevel().damageSources().lava());
        kill(helper, second, helper.getLevel().damageSources().lava());
        final var moments = Moments.pending(helper.getLevel().getServer());

        helper.assertValueEqual(deathsOf(moments, second).size(), 1, "second's deaths");
        helper.assertValueEqual(firstsOf(moments, first), List.of("cause_of_death:minecraft:lava"), "first's firsts");
        helper.assertValueEqual(firstsOf(moments, second), List.of(), "second's firsts");
        helper.succeed();
    }

    @GameTest
    public void onlyTheFirstToEarnAnAdvancementIsAFirst(GameTestHelper helper) {
        final var first = player(helper);
        final var second = player(helper);

        award(helper, first, "story/mine_stone");
        award(helper, second, "story/mine_stone");
        final var moments = Moments.pending(helper.getLevel().getServer());

        helper.assertValueEqual(
            moments.advancements().stream()
                .filter(earned -> earned.player().equals(second.getUUID()))
                .map(Issue.Earned::advancement)
                .toList(),
            List.of("minecraft:story/mine_stone"),
            "second's advancements"
        );
        helper.assertValueEqual(
            firstsOf(moments, first),
            List.of("advancement:minecraft:story/mine_stone"),
            "first's firsts"
        );
        helper.assertValueEqual(firstsOf(moments, second), List.of(), "second's firsts");
        helper.succeed();
    }

    @GameTest
    public void excludedPlayersDeathsAreNotRecordedOrFirsts(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var excludedPlayer = player(helper);
        final var player = player(helper);
        final var excluded = PlayerSelection.of(List.of(excludedPlayer.getUUID().toString()));
        final var source = helper.getLevel().damageSources().sweetBerryBush();

        Moments.recordDeath(excludedPlayer, source, Component.literal("Poked"), excluded, Clock.systemUTC());
        Moments.recordDeath(player, source, Component.literal("Poked"), excluded, Clock.systemUTC());
        final var moments = Moments.pending(server);

        helper.assertValueEqual(deathsOf(moments, excludedPlayer), List.of(), "excluded player's deaths");
        helper.assertValueEqual(
            firstsOf(moments, player),
            List.of("cause_of_death:minecraft:sweet_berry_bush"),
            "firsts"
        );
        helper.succeed();
    }

    @GameTest
    public void excludedPlayersAdvancementsAreNotRecordedOrFirsts(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var excludedPlayer = player(helper);
        final var player = player(helper);
        final var excluded = PlayerSelection.of(List.of(excludedPlayer.getUUID().toString()));
        final var advancement = advancement(helper, "husbandry/tame_an_animal");

        Moments.recordAdvancement(excludedPlayer, advancement, excluded, Clock.systemUTC());
        Moments.recordAdvancement(player, advancement, excluded, Clock.systemUTC());
        final var moments = Moments.pending(server);

        helper.assertValueEqual(
            moments.advancements().stream()
                .map(Issue.Earned::player)
                .filter(List.of(excludedPlayer.getUUID(), player.getUUID())::contains)
                .toList(),
            List.of(player.getUUID()),
            "who earned it"
        );
        helper.assertValueEqual(
            firstsOf(moments, player),
            List.of("advancement:minecraft:husbandry/tame_an_animal"),
            "firsts"
        );
        helper.succeed();
    }

    @GameTest
    public void forgettingMomentsClearsThem(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);

        kill(helper, player, helper.getLevel().damageSources().drown());
        helper.assertValueEqual(deathsOf(Moments.pending(server), player).size(), 1, "deaths before forgetting");

        Moments.forget(server);
        helper.assertValueEqual(deathsOf(Moments.pending(server), player), List.of(), "deaths after forgetting");
        helper.succeed();
    }

    @GameTest
    public void seedingOnlyHappensOnce(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var endermite = EntityTypes.ENDERMITE.create(helper.getLevel(), EntitySpawnReason.COMMAND);
        // An offline player killed by an endermite, saved after the world was seeded on start-up
        final var stats = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(UUID.randomUUID() + ".json");

        try {
            Files.createDirectories(stats.getParent());
            Files.writeString(
                stats, """
                    {"stats": {"minecraft:killed_by": {"minecraft:endermite": 1}}, "DataVersion": %d}
                    """.formatted(SharedConstants.getCurrentVersion().dataVersion().version())
            );

            Moments.seed(server, PlayerSelection.of(List.of()));
            // Nobody else in these tests is killed by an endermite
            kill(helper, player, helper.getLevel().damageSources().mobAttack(endermite));
        } finally {
            Files.deleteIfExists(stats);
        }

        // Seeding again didn't note the saved death, so this one is still a first
        helper.assertValueEqual(
            firstsOf(Moments.pending(server), player),
            List.of("killer:minecraft:endermite"),
            "firsts"
        );
        helper.succeed();
    }

    @GameTest
    public void existingMomentsAreReadFromPlayersSavedFiles(GameTestHelper helper) throws IOException {
        final var server = helper.getLevel().getServer();
        // An offline player who played before Digest was added
        final var id = UUID.randomUUID();
        final var advancements = server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json");
        final var stats = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json");

        try {
            Files.createDirectories(advancements.getParent());
            Files.writeString(
                advancements, """
                    {
                        "minecraft:nether/find_fortress": {"criteria": {"fortress": "2026-01-01 00:00:00 +0000"}, "done": true},
                        "minecraft:nether/explore_nether": {"criteria": {}, "done": false},
                        "minecraft:recipes/decorations/crafting_table": {"criteria": {}, "done": true},
                        "DataVersion": 1
                    }
                    """
            );
            Files.createDirectories(stats.getParent());
            Files.writeString(
                stats, """
                    {"stats": {"minecraft:killed_by": {"minecraft:enderman": 1}}, "DataVersion": %d}
                    """.formatted(SharedConstants.getCurrentVersion().dataVersion().version())
            );

            final var existing = Moments.existing(server, PlayerSelection.of(List.of()));

            helper.assertTrue(
                existing.contains("advancement:minecraft:nether/find_fortress"),
                "Earned advancement should have happened"
            );
            helper.assertFalse(
                existing.contains("advancement:minecraft:nether/explore_nether"),
                "Unfinished advancement shouldn't have happened"
            );
            // Recipes are advancements the game doesn't announce, so they're never firsts
            helper.assertFalse(
                existing.contains("advancement:minecraft:recipes/decorations/crafting_table"),
                "Unannounced advancement shouldn't count"
            );
            helper.assertTrue(existing.contains("killer:minecraft:enderman"), "Killer from stats should have happened");

            final var excluding = Moments.existing(server, PlayerSelection.of(List.of(id.toString())));
            helper.assertFalse(
                excluding.contains("advancement:minecraft:nether/find_fortress"),
                "Excluded player's advancement shouldn't count"
            );
            helper.assertFalse(
                excluding.contains("killer:minecraft:enderman"),
                "Excluded player's killer shouldn't count"
            );
        } finally {
            Files.deleteIfExists(advancements);
            Files.deleteIfExists(stats);
        }

        helper.succeed();
    }
}
