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

    private static EditMode mode(ServerPlayer player) {
        return ZoneEditor.edit(player).orElseThrow().mode();
    }
}
