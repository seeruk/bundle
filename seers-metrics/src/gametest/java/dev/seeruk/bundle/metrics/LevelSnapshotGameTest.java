package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.core.testing.TestPlayers;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

public class LevelSnapshotGameTest {
    // Other tests' players, entities, and blocks are in the same level, so these check how much the
    // counts change by, with nothing else happening in between

    @GameTest
    public void countsEntitiesByType(GameTestHelper helper) {
        final var before = LevelSnapshot.of(helper.getLevel()).entities();

        helper.spawn(EntityTypes.SNIFFER, 1, 1, 1);
        helper.spawn(EntityTypes.SNIFFER, 2, 1, 1);
        helper.spawn(EntityTypes.ARMADILLO, 1, 1, 2);
        final var after = LevelSnapshot.of(helper.getLevel()).entities();

        helper.assertValueEqual(
            after.get(EntityTypes.SNIFFER) - before.getOrDefault(EntityTypes.SNIFFER, 0),
            2,
            "sniffers"
        );
        helper.assertValueEqual(
            after.get(EntityTypes.ARMADILLO) - before.getOrDefault(EntityTypes.ARMADILLO, 0),
            1,
            "armadillos"
        );
        helper.succeed();
    }

    @GameTest
    public void countsPlayers(GameTestHelper helper) {
        final var before = LevelSnapshot.of(helper.getLevel()).players();

        TestPlayers.player(helper);

        helper.assertValueEqual(LevelSnapshot.of(helper.getLevel()).players() - before, 1, "players");
        helper.succeed();
    }

    @GameTest
    public void countsOnlyTickingBlockEntities(GameTestHelper helper) {
        final var before = LevelSnapshot.of(helper.getLevel()).tickingBlockEntities();

        helper.setBlock(1, 1, 1, Blocks.HOPPER);
        // Has a block entity, but it doesn't tick
        helper.setBlock(2, 1, 1, Blocks.BARREL);

        helper.assertValueEqual(
            LevelSnapshot.of(helper.getLevel()).tickingBlockEntities() - before,
            1,
            "ticking block entities"
        );
        helper.succeed();
    }

    @GameTest
    public void leavesOutBlockEntitiesTooFarAwayToTick(GameTestHelper helper) {
        final var level = helper.getLevel();
        final var pos = farAway(helper, 1000);
        level.getChunkAt(pos);
        final var before = LevelSnapshot.of(level).tickingBlockEntities();

        level.setBlockAndUpdate(pos, Blocks.HOPPER.defaultBlockState());

        helper.assertValueEqual(LevelSnapshot.of(level).tickingBlockEntities() - before, 0, "ticking block entities");
        helper.succeed();
    }

    @GameTest
    public void countsTickingChunks(GameTestHelper helper) {
        final var chunks = LevelSnapshot.of(helper.getLevel()).chunks();

        // At least the chunk this test is in
        helper.assertTrue(chunks.ticking() > 0, "No chunks were ticking");
        helper.succeed();
    }

    @GameTest
    public void countsLoadedChunksThatArentTicking(GameTestHelper helper) {
        final var level = helper.getLevel();
        final var before = LevelSnapshot.of(level).chunks();

        // Loads the chunk, but doesn't keep it active
        level.getChunkAt(farAway(helper, 2000));

        final var after = LevelSnapshot.of(level).chunks();
        helper.assertTrue(
            after.loaded() - after.ticking() > before.loaded() - before.ticking(),
            "The chunk wasn't counted as loaded, but not ticking"
        );
        helper.succeed();
    }

    private static BlockPos farAway(GameTestHelper helper, int blocks) {
        return helper.absolutePos(BlockPos.ZERO).offset(blocks, 0, blocks);
    }
}
