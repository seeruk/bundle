package dev.seeruk.bundle.resourcezones.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.testing.TestCommands;
import dev.seeruk.bundle.resourcezones.ResourceZones;
import dev.seeruk.bundle.resourcezones.SeersResourceZones;
import dev.seeruk.bundle.resourcezones.edit.EditMode;
import dev.seeruk.bundle.resourcezones.edit.ZoneEditor;
import dev.seeruk.bundle.resourcezones.particles.ParticleIntensity;
import dev.seeruk.bundle.resourcezones.particles.ParticleStyle;
import dev.seeruk.bundle.resourcezones.particles.ZoneParticles;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.List;

import static dev.seeruk.bundle.core.testing.TestCommands.adminSource;
import static dev.seeruk.bundle.core.testing.TestCommands.execute;
import static dev.seeruk.bundle.core.testing.TestCommands.executeAsAdmin;
import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;
import static dev.seeruk.bundle.resourcezones.ResourceZonesFixtures.moveTo;

// Zones are shared by the whole test server, so each test uses its own chunk
public class ResourceZonesCommandGameTest {
    private static final String NAME = ResourceZonesCommand.NAME;
    private static final String BORDERS = NAME + " borders";
    private static final String PARTICLES = BORDERS + " particles";
    private static final String EDIT = NAME + " edit";

    @GameTest
    public void registersNameAndNamespacedName(GameTestHelper helper) {
        final var root = TestCommands.dispatcher(helper.getLevel().getServer()).getRoot();

        helper.assertTrue(
            root.getChild(NAME) != null,
            "Command not registered as " + NAME
        );
        helper.assertTrue(
            root.getChild(SeersResourceZones.MOD_ID + ":" + NAME) != null,
            "Command not registered as " + SeersResourceZones.MOD_ID + ":" + NAME
        );
        helper.succeed();
    }

    @GameTest
    public void onlyAdminsCanChangeZones(GameTestHelper helper) {
        final var player = player(helper);
        final var command = TestCommands.dispatcher(helper.getLevel().getServer()).getRoot()
            .getChild(NAME);

        for (final var subcommand : List.of("add", "remove", "commit", "discard", "edit")) {
            final var node = command.getChild(subcommand);
            helper.assertFalse(node.canUse(player.createCommandSourceStack()), "Player could use " + subcommand);
            helper.assertTrue(node.canUse(adminSource(player)), "Admin couldn't use " + subcommand);
        }
        helper.succeed();
    }

    @GameTest
    public void addsTheCurrentChunk(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var chunk = new ChunkPos(2000, 0);
        moveTo(player, chunk);

        final var result = executeAsAdmin(helper, player, NAME + " add");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(mode(player), EditMode.PAUSED, "mode");
        helper.assertFalse(ResourceZones.contains(server, player.level().dimension(), chunk), "Chunk was saved before commit");

        helper.assertValueEqual(executeAsAdmin(helper, player, NAME + " commit"), 1, "commit result");
        helper.assertTrue(
            ResourceZones.contains(server, player.level().dimension(), chunk),
            "Chunk wasn't in a zone after commit"
        );
        helper.succeed();
    }

    @GameTest
    public void addsTheChunkWithTheGivenBlock(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var chunk = new ChunkPos(2001, -1);

        final var result = executeAsAdmin(helper, player, NAME + " add 32017 -15");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(mode(player), EditMode.PAUSED, "mode");
        helper.assertFalse(ResourceZones.contains(server, player.level().dimension(), chunk), "Chunk was saved before commit");

        executeAsAdmin(helper, player, NAME + " commit");
        helper.assertTrue(
            ResourceZones.contains(server, player.level().dimension(), chunk),
            "Chunk wasn't in a zone"
        );
        helper.succeed();
    }

    @GameTest
    public void addingAChunkAlreadyInAZoneFails(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        ResourceZones.add(helper.getLevel().getServer(), player.level().dimension(), new ChunkPos(2002, 0));

        final var result = executeAsAdmin(helper, player, NAME + " add 32032 0");

        helper.assertValueEqual(result, 0, "command result");
        helper.assertFalse(ZoneEditor.isEditing(player), "Failed add started an edit");
        helper.succeed();
    }

    @GameTest
    public void removesTheChunk(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var chunk = new ChunkPos(2003, 0);
        ResourceZones.add(server, player.level().dimension(), chunk);

        final var result = executeAsAdmin(helper, player, NAME + " remove 32048 0");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(mode(player), EditMode.PAUSED, "mode");
        helper.assertTrue(ResourceZones.contains(server, player.level().dimension(), chunk), "Chunk was removed before commit");

        executeAsAdmin(helper, player, NAME + " commit");
        helper.assertFalse(
            ResourceZones.contains(server, player.level().dimension(), chunk),
            "Chunk was still in a zone"
        );
        helper.succeed();
    }

    @GameTest
    public void removingAChunkNotInAZoneFails(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        final var result = executeAsAdmin(helper, player, NAME + " remove 32064 0");

        helper.assertValueEqual(result, 0, "command result");
        helper.assertFalse(ZoneEditor.isEditing(player), "Failed remove started an edit");
        helper.succeed();
    }

    @GameTest
    public void stagingPreservesCurrentEditMode(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        executeAsAdmin(helper, player, EDIT + " remove");

        final var result = executeAsAdmin(helper, player, NAME + " add 32080 0");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(mode(player), EditMode.REMOVE, "mode");
        helper.succeed();
    }

    @GameTest
    public void addsAndRemovesARectangleOfChunksWithReversedCornersAndNegativeCoords(GameTestHelper helper)
        throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var dimension = player.level().dimension();

        // Block (32111, -1) is chunk (2006, -1); block (32080, -17) is chunk (2005, -2) -> 2x2 = 4 chunks
        final var result = executeAsAdmin(helper, player, NAME + " add 32111 -1 32080 -17");
        helper.assertValueEqual(result, 1, "add result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().added(), 4L, "staged adds");
        helper.assertValueEqual(mode(player), EditMode.PAUSED, "mode");

        // Running the same rectangle again fails because all 4 are already staged
        helper.assertValueEqual(executeAsAdmin(helper, player, NAME + " add 32080 -17 32111 -1"), 0, "duplicate add result");

        executeAsAdmin(helper, player, NAME + " commit");
        for (var x = 2005; x <= 2006; x++) {
            for (var z = -2; z <= -1; z++) {
                helper.assertTrue(
                    ResourceZones.contains(server, dimension, new ChunkPos(x, z)),
                    "Chunk [%d, %d] wasn't added".formatted(x, z)
                );
            }
        }

        // Remove the same rectangle
        helper.assertValueEqual(executeAsAdmin(helper, player, NAME + " remove 32111 -1 32080 -17"), 1, "remove result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().removed(), 4L, "staged removes");
        executeAsAdmin(helper, player, NAME + " commit");
        for (var x = 2005; x <= 2006; x++) {
            for (var z = -2; z <= -1; z++) {
                helper.assertFalse(
                    ResourceZones.contains(server, dimension, new ChunkPos(x, z)),
                    "Chunk [%d, %d] wasn't removed".formatted(x, z)
                );
            }
        }
        helper.succeed();
    }

    @GameTest
    public void addsARectangleWithPartialOverlap(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var dimension = player.level().dimension();
        ResourceZones.add(server, dimension, new ChunkPos(2030, 0));

        // Chunks (2030, 0), (2031, 0), (2032, 0)
        final var result = executeAsAdmin(helper, player, NAME + " add 32480 0 32512 0");

        helper.assertValueEqual(result, 1, "add result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().added(), 2L, "staged adds");
        helper.succeed();
    }

    @GameTest
    public void sameChunkCornersActAsSingleChunk(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        // Both blocks are inside chunk (2035, 0)
        final var result = executeAsAdmin(helper, player, NAME + " add 32560 0 32575 15");

        helper.assertValueEqual(result, 1, "add result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().added(), 1L, "staged adds");
        helper.succeed();
    }

    @GameTest
    public void rejectsARectangleOverTheLimit(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        // 129x129 = 16,641 chunks > MAX_RECTANGLE_CHUNKS (16,384)
        final var result = executeAsAdmin(helper, player, NAME + " add 0 0 2048 2048");

        helper.assertValueEqual(result, 0, "command result");
        helper.assertFalse(ZoneEditor.isEditing(player), "Rejected rectangle started an edit");
        helper.succeed();
    }

    @GameTest
    public void consoleAppliesChangesDirectlyWithoutStaging(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var source = server.createCommandSourceStack().withSuppressedOutput();
        final var dispatcher = TestCommands.dispatcher(server);

        // Chunks (2040, 0) and (2041, 0)
        final var added = dispatcher.execute(NAME + " add 32640 0 32656 0", source);
        helper.assertValueEqual(added, 1, "add result");
        helper.assertTrue(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2040, 0)), "Chunk 2040 not added");
        helper.assertTrue(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2041, 0)), "Chunk 2041 not added");

        final var removed = dispatcher.execute(NAME + " remove 32640 0", source);
        helper.assertValueEqual(removed, 1, "remove result");
        helper.assertFalse(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2040, 0)), "Chunk 2040 not removed");
        helper.assertTrue(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2041, 0)), "Chunk 2041 was removed");
        helper.succeed();
    }

    @GameTest
    public void actingOnTheCurrentChunkNeedsAnEntity(GameTestHelper helper) {
        // The console runs commands from the world spawn, which it shouldn't add to a zone
        final var server = helper.getLevel().getServer();
        final var source = server.createCommandSourceStack().withSuppressedOutput();

        for (final var subcommand : List.of("add", "remove")) {
            try {
                TestCommands.dispatcher(server).execute(NAME + " " + subcommand, source);
                helper.fail("The console could " + subcommand + " the current chunk");
            } catch (CommandSyntaxException e) {
                // Expected
            }
        }

        helper.assertFalse(
            ResourceZones.contains(server, Level.OVERWORLD, ChunkPos.containing(server.getRespawnData().pos())),
            "Spawn chunk was in a zone"
        );
        helper.succeed();
    }

    @GameTest
    public void startsAndPausesEditing(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        helper.assertValueEqual(executeAsAdmin(helper, player, EDIT + " remove"), 1, "remove result");
        helper.assertValueEqual(mode(player), EditMode.REMOVE, "mode");
        helper.assertValueEqual(executeAsAdmin(helper, player, EDIT + " pause"), 1, "pause result");
        helper.assertValueEqual(mode(player), EditMode.PAUSED, "mode");
        helper.assertValueEqual(executeAsAdmin(helper, player, EDIT + " add"), 1, "add result");
        helper.assertValueEqual(mode(player), EditMode.ADD, "mode");
        helper.assertValueEqual(executeAsAdmin(helper, player, EDIT), 1, "describe result");
        helper.succeed();
    }

    @GameTest
    public void commitsTheEdit(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var chunk = new ChunkPos(2010, 0);
        moveTo(player, chunk);
        executeAsAdmin(helper, player, EDIT + " add");
        ZoneEditor.mark(player);

        final var result = executeAsAdmin(helper, player, NAME + " commit");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertTrue(
            ResourceZones.contains(helper.getLevel().getServer(), player.level().dimension(), chunk),
            "Chunk wasn't in a zone"
        );
        helper.assertFalse(ZoneEditor.isEditing(player), "Player was still editing");
        helper.succeed();
    }

    @GameTest
    public void discardsTheEdit(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        final var chunk = new ChunkPos(2020, 0);
        moveTo(player, chunk);
        executeAsAdmin(helper, player, EDIT + " add");
        ZoneEditor.mark(player);

        final var result = executeAsAdmin(helper, player, NAME + " discard");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertFalse(
            ResourceZones.contains(helper.getLevel().getServer(), player.level().dimension(), chunk),
            "Chunk was in a zone"
        );
        helper.assertFalse(ZoneEditor.isEditing(player), "Player was still editing");
        helper.succeed();
    }

    @GameTest
    public void editingCommandsFailWithoutAnEdit(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        for (final var subcommand : List.of(" edit", " edit pause", " commit", " discard")) {
            helper.assertValueEqual(
                executeAsAdmin(helper, player, NAME + subcommand),
                0,
                subcommand + " result"
            );
        }
        helper.succeed();
    }

    @GameTest
    public void showsBorderSettings(GameTestHelper helper) throws CommandSyntaxException {
        helper.assertValueEqual(execute(helper, player(helper), BORDERS), 1, "command result");
        helper.assertValueEqual(execute(helper, player(helper), PARTICLES), 1, "particles result");
        helper.succeed();
    }

    @GameTest
    public void turnsBordersOnAndOffWithoutLosingParticleIntensity(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);
        execute(helper, player, PARTICLES + " low");

        helper.assertValueEqual(execute(helper, player, BORDERS + " on"), 1, "on result");
        helper.assertTrue(ZoneParticles.settings(player).visible(), "borders should be visible");

        helper.assertValueEqual(execute(helper, player, BORDERS + " off"), 1, "off result");
        helper.assertFalse(ZoneParticles.settings(player).visible(), "borders should be hidden");
        helper.assertValueEqual(ZoneParticles.settings(player).intensity(), ParticleIntensity.LOW, "intensity kept");
        helper.succeed();
    }

    @GameTest
    public void setsParticleIntensity(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        final var result = execute(helper, player, PARTICLES + " low");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(ZoneParticles.settings(player).intensity(), ParticleIntensity.LOW, "intensity");
        helper.succeed();
    }

    @GameTest
    public void setsParticleStyle(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        final var result = execute(helper, player, PARTICLES + " style wall");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(ZoneParticles.settings(player).style(), ParticleStyle.WALL, "style");
        helper.succeed();
    }

    @GameTest
    public void bordersReplyWithTheConfiguredMessages(GameTestHelper helper) throws CommandSyntaxException {
        final var player = player(helper);

        // Runs without suppressed output, so the replies can be read
        final var dispatcher = TestCommands.dispatcher(helper.getLevel().getServer());
        for (final var subcommand : List.of(" on", " particles low", " particles style wall", " particles", " off", "")) {
            dispatcher.execute(BORDERS + subcommand, player.createCommandSourceStack());
        }

        helper.assertValueEqual(
            takeSystemMessages(player),
            List.of(
                "Resource zone borders turned on",
                "Resource zone border particles set to low",
                "Resource zone border particles set to the wall style",
                "Resource zone border particles: low, wall style",
                "Resource zone borders turned off",
                "Resource zone borders: off (particles: low, wall style)"
            ),
            "replies"
        );
        helper.succeed();
    }

    @GameTest
    public void addsAndRemovesABiomeFromTheCommand(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var dimension = player.level().dimension();

        // Resolve the actual biome in the GameTest world rather than assuming a specific preset.
        final var level = helper.getLevel();
        final var biomeId = level.getBiome(new BlockPos(33600, 0, 0)).unwrapKey().orElseThrow().identifier().toString();
        final var otherBiomeId = biomeId.equals("minecraft:desert") ? "minecraft:plains" : "minecraft:desert";

        // With tile size 2 and radius 2: 3x3 tiles covering [2098..2103, -2..3] = 36 chunks around chunk (2100, 0).
        final var wrongBiome = executeAsAdmin(helper, player, NAME + " add biome " + otherBiomeId + " 2 33600 0");
        helper.assertValueEqual(wrongBiome, 0, "wrong biome result");
        helper.assertFalse(ZoneEditor.isEditing(player), "Failed biome add started an edit");

        final var added = executeAsAdmin(helper, player, NAME + " add biome " + biomeId + " 2 33600 0");
        helper.assertValueEqual(added, 1, "add biome result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().added(), 36L, "staged biome adds");
        helper.assertValueEqual(mode(player), EditMode.PAUSED, "mode");
        executeAsAdmin(helper, player, NAME + " commit");
        helper.assertTrue(ResourceZones.contains(server, dimension, new ChunkPos(2100, 0)), "Center chunk wasn't added");
        helper.assertTrue(ResourceZones.contains(server, dimension, new ChunkPos(2098, -2)), "North-west tile chunk wasn't added");
        helper.assertTrue(ResourceZones.contains(server, dimension, new ChunkPos(2103, 3)), "South-east tile chunk wasn't added");
        helper.assertFalse(ResourceZones.contains(server, dimension, new ChunkPos(2097, 0)), "Out-of-radius chunk was added");

        final var removed = executeAsAdmin(helper, player, NAME + " remove biome " + biomeId + " 2 33600 0");
        helper.assertValueEqual(removed, 1, "remove biome result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().removed(), 36L, "staged biome removes");
        executeAsAdmin(helper, player, NAME + " commit");
        helper.assertFalse(ResourceZones.contains(server, dimension, new ChunkPos(2100, 0)), "Center chunk wasn't removed");
        helper.assertFalse(ResourceZones.contains(server, dimension, new ChunkPos(2098, -2)), "North-west tile chunk wasn't removed");
        helper.succeed();
    }

    @GameTest
    public void expandsBiomePastAlreadyClaimedChunks(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var dimension = player.level().dimension();

        // Pre-claim the center 2x2 tile at (2120, 0)..(2121, 1)
        for (var x = 2120; x <= 2121; x++) {
            for (var z = 0; z <= 1; z++) {
                ResourceZones.add(server, dimension, new ChunkPos(x, z));
            }
        }

        final var biomeId = helper.getLevel().getBiome(new BlockPos(33920, 0, 0)).unwrapKey().orElseThrow().identifier().toString();

        // Expanding from inside the claimed tile stages only the 32 surrounding unclaimed chunks
        final var added = executeAsAdmin(helper, player, NAME + " add biome " + biomeId + " 2 33920 0");
        helper.assertValueEqual(added, 1, "expand biome result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().added(), 32L, "staged unclaimed adds");

        // Expanding again with radius 4 (5x5 = 25 tiles = 100 chunks) walks past both the saved tile
        // and the uncommitted staged ring (36 chunks total), staging only the remaining 64 chunks
        final var expanded = executeAsAdmin(helper, player, NAME + " add biome " + biomeId + " 4 33920 0");
        helper.assertValueEqual(expanded, 1, "second expand biome result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().added(), 96L, "total staged adds");
        helper.assertTrue(ResourceZones.contains(server, dimension, new ChunkPos(2120, 0)), "Claimed center chunk was lost");
        executeAsAdmin(helper, player, NAME + " discard");
        helper.succeed();
    }

    @GameTest
    public void removesEntireConnectedZone(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var player = player(helper);
        final var dimension = player.level().dimension();

        // Connected 3-chunk L-shape and an isolated chunk
        ResourceZones.add(server, dimension, new ChunkPos(2140, 0));
        ResourceZones.add(server, dimension, new ChunkPos(2141, 0));
        ResourceZones.add(server, dimension, new ChunkPos(2141, 1));
        ResourceZones.add(server, dimension, new ChunkPos(2145, 0));

        // Unzoned chunk fails cleanly
        helper.assertValueEqual(executeAsAdmin(helper, player, NAME + " remove zone 34240 64"), 0, "unzoned result");

        // Block (34240, 0) is inside chunk (2140, 0)
        final var result = executeAsAdmin(helper, player, NAME + " remove zone 34240 0");
        helper.assertValueEqual(result, 1, "remove zone result");
        helper.assertValueEqual(ZoneEditor.edit(player).orElseThrow().removed(), 3L, "staged zone removes");
        helper.assertValueEqual(mode(player), EditMode.PAUSED, "mode");

        // Running remove zone again while staged for removal reports already staged
        final var repeat = executeAsAdmin(helper, player, NAME + " remove zone 34240 0");
        helper.assertValueEqual(repeat, 0, "already-staged remove zone result");

        executeAsAdmin(helper, player, NAME + " commit");
        helper.assertFalse(ResourceZones.contains(server, dimension, new ChunkPos(2140, 0)), "Chunk 2140,0 remained");
        helper.assertFalse(ResourceZones.contains(server, dimension, new ChunkPos(2141, 0)), "Chunk 2141,0 remained");
        helper.assertFalse(ResourceZones.contains(server, dimension, new ChunkPos(2141, 1)), "Chunk 2141,1 remained");
        helper.assertTrue(ResourceZones.contains(server, dimension, new ChunkPos(2145, 0)), "Separate zone was removed");
        helper.succeed();
    }

    @GameTest
    public void consoleAppliesBiomeAndRemoveZoneDirectly(GameTestHelper helper) throws CommandSyntaxException {
        final var server = helper.getLevel().getServer();
        final var source = server.createCommandSourceStack().withSuppressedOutput();
        final var dispatcher = TestCommands.dispatcher(server);

        final var biomeId = helper.getLevel().getBiome(new BlockPos(34560, 0, 0)).unwrapKey().orElseThrow().identifier().toString();

        // Chunk (2160, 0) = block (34560, 0) with radius 0 adds just the snapped 2x2 tile
        final var added = dispatcher.execute(NAME + " add biome " + biomeId + " 0 34560 0", source);
        helper.assertValueEqual(added, 1, "console add biome result");
        helper.assertTrue(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2160, 0)), "Chunk 2160,0 not added");
        helper.assertTrue(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2161, 1)), "Chunk 2161,1 not added");

        final var removed = dispatcher.execute(NAME + " remove zone 34560 0", source);
        helper.assertValueEqual(removed, 1, "console remove zone result");
        helper.assertFalse(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2160, 0)), "Chunk 2160,0 not removed");
        helper.assertFalse(ResourceZones.contains(server, Level.OVERWORLD, new ChunkPos(2161, 1)), "Chunk 2161,1 not removed");
        helper.succeed();
    }

    private static EditMode mode(ServerPlayer player) {
        return ZoneEditor.edit(player).orElseThrow().mode();
    }
}
