package dev.seeruk.bundle.resourcezones;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.stats.ScoreboardStat;
import dev.seeruk.bundle.core.testing.TestCommands;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;

import java.util.List;

import static dev.seeruk.bundle.core.testing.StatScores.score;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.resourcezones.ResourceZonesFixtures.addZoneChunk;
import static dev.seeruk.bundle.resourcezones.ResourceZonesFixtures.moveTo;

// Zones are shared by the whole test server, so each test uses its own chunks
public class ResourceZonesStatsGameTest {
    private static final List<ScoreboardStat> STATS = List.of(
        ResourceZonesStats.ZONE_TICKS,
        ResourceZonesStats.ZONE_ENTRIES,
        ResourceZonesStats.BLOCKS_MINED
    );

    @GameTest
    public void objectivesExistAfterServerStarts(GameTestHelper helper) {
        final var scoreboard = helper.getLevel().getServer().getScoreboard();

        for (final var stat : STATS) {
            helper.assertTrue(
                scoreboard.getObjective(stat.objectiveId()) != null,
                "Objective " + stat.objectiveId() + " doesn't exist"
            );
        }
        helper.succeed();
    }

    @GameTest
    public void objectivesCanBeUsedInCommands(GameTestHelper helper) {
        // Malformed objective names can stop objective-related commands from working, even though
        // the objective itself exists
        final var server = helper.getLevel().getServer();
        final var dispatcher = TestCommands.dispatcher(server);
        final var source = server.createCommandSourceStack().withSuppressedOutput();

        try {
            for (final var stat : STATS) {
                dispatcher.execute("scoreboard objectives setdisplay sidebar " + stat.objectiveId(), source);
            }
            dispatcher.execute("scoreboard objectives setdisplay sidebar", source);
        } catch (CommandSyntaxException e) {
            helper.fail("Objective couldn't be used in a command: " + e.getMessage());
        }

        helper.succeed();
    }

    @GameTest
    public void playersInZonesGainOneTickPerTick(GameTestHelper helper) {
        final var inside = player(helper);
        final var outside = player(helper);
        moveTo(inside, addZoneChunk(helper, inside, new ChunkPos(6000, 0)));
        moveTo(outside, new ChunkPos(6001, 0));
        ZonePresence.update(inside);
        ZonePresence.update(outside);
        final var insideBefore = score(inside, ResourceZonesStats.ZONE_TICKS);
        final var outsideBefore = score(outside, ResourceZonesStats.ZONE_TICKS);

        ResourceZonesStats.recordZoneTick(helper.getLevel().getServer());

        helper.assertValueEqual(
            score(inside, ResourceZonesStats.ZONE_TICKS) - insideBefore,
            1,
            "inside player's score increase"
        );
        helper.assertValueEqual(
            score(outside, ResourceZonesStats.ZONE_TICKS) - outsideBefore,
            0,
            "outside player's score increase"
        );
        helper.succeed();
    }

    @GameTest
    public void deadPlayersDontGainTicks(GameTestHelper helper) {
        final var player = player(helper);
        moveTo(player, addZoneChunk(helper, player, new ChunkPos(6002, 0)));
        ZonePresence.update(player);
        player.setHealth(0);
        final var before = score(player, ResourceZonesStats.ZONE_TICKS);

        ResourceZonesStats.recordZoneTick(helper.getLevel().getServer());

        helper.assertValueEqual(score(player, ResourceZonesStats.ZONE_TICKS) - before, 0, "score increase");
        helper.succeed();
    }

    @GameTest
    public void enteringAZoneCountsAsAnEntry(GameTestHelper helper) {
        final var player = player(helper);
        moveTo(player, new ChunkPos(6010, 0));
        ZonePresence.update(player);
        final var before = score(player, ResourceZonesStats.ZONE_ENTRIES);

        moveTo(player, addZoneChunk(helper, player, new ChunkPos(6011, 0)));
        ZonePresence.update(player);

        helper.assertValueEqual(score(player, ResourceZonesStats.ZONE_ENTRIES) - before, 1, "score increase");
        helper.succeed();
    }

    @GameTest
    public void onlyBlocksMinedInZonesCount(GameTestHelper helper) {
        final var player = player(helper);
        final var chunk = addZoneChunk(helper, player, new ChunkPos(6020, 0));
        final var before = score(player, ResourceZonesStats.BLOCKS_MINED);

        ResourceZonesStats.recordBlockMined(helper.getLevel(), player, chunk.getMiddleBlockPosition(64));
        ResourceZonesStats.recordBlockMined(helper.getLevel(), player, new BlockPos(6021 * 16, 64, 0));

        helper.assertValueEqual(score(player, ResourceZonesStats.BLOCKS_MINED) - before, 1, "score increase");
        helper.succeed();
    }

    @GameTest
    public void onlyBlocksMinedInSurvivalCount(GameTestHelper helper) {
        final var survival = player(helper);
        final var creative = player(helper);
        final var adventure = player(helper);
        creative.setGameMode(GameType.CREATIVE);
        adventure.setGameMode(GameType.ADVENTURE);
        final var pos = addZoneChunk(helper, survival, new ChunkPos(6030, 0)).getMiddleBlockPosition(64);
        final var survivalBefore = score(survival, ResourceZonesStats.BLOCKS_MINED);
        final var creativeBefore = score(creative, ResourceZonesStats.BLOCKS_MINED);
        final var adventureBefore = score(adventure, ResourceZonesStats.BLOCKS_MINED);

        ResourceZonesStats.recordBlockMined(helper.getLevel(), survival, pos);
        ResourceZonesStats.recordBlockMined(helper.getLevel(), creative, pos);
        ResourceZonesStats.recordBlockMined(helper.getLevel(), adventure, pos);

        final var stat = ResourceZonesStats.BLOCKS_MINED;
        helper.assertValueEqual(score(survival, stat) - survivalBefore, 1, "Survival score increase");
        helper.assertValueEqual(score(creative, stat) - creativeBefore, 0, "Creative score increase");
        helper.assertValueEqual(score(adventure, stat) - adventureBefore, 0, "Adventure score increase");
        helper.succeed();
    }
}
