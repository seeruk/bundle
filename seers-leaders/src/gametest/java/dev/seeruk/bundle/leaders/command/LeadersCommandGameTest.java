package dev.seeruk.bundle.leaders.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.seeruk.bundle.core.testing.TestCommands;
import dev.seeruk.bundle.leaders.LeaderMannequins;
import dev.seeruk.bundle.leaders.Seat;
import dev.seeruk.bundle.leaders.SeersLeaders;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

import static dev.seeruk.bundle.core.testing.TestCommands.execute;
import static dev.seeruk.bundle.core.testing.TestCommands.executeAsAdmin;
import static dev.seeruk.bundle.leaders.LeadersFixtures.mannequinsOnBlock;
import static dev.seeruk.bundle.leaders.LeadersFixtures.playerFacingBlock;

public class LeadersCommandGameTest {
    // The command uses the server's config, so these use categories from its defaults, i.e.
    // `miner` and `monthly_miner`.

    @GameTest
    public void registersNameAndNamespacedName(GameTestHelper helper) {
        final var root = TestCommands.dispatcher(helper.getLevel().getServer()).getRoot();

        helper.assertTrue(
            root.getChild(LeadersCommand.NAME) != null,
            "Command not registered as " + LeadersCommand.NAME
        );
        helper.assertTrue(
            root.getChild(SeersLeaders.MOD_ID + ":" + LeadersCommand.NAME) != null,
            "Command not registered as " + SeersLeaders.MOD_ID + ":" + LeadersCommand.NAME
        );
        helper.succeed();
    }

    @GameTest
    public void placePlacesMannequinForTheSeat(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);

        final var result = executeAsAdmin(helper, player, LeadersCommand.NAME + " place miner 2");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(
            mannequinsOnBlock(helper).stream().map(LeaderMannequins::seat).toList(),
            List.of(Optional.of(new Seat("miner", 2))),
            "seats"
        );
        helper.succeed();
    }

    @GameTest
    public void placeDefaultsToFirstPlace(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);

        executeAsAdmin(helper, player, LeadersCommand.NAME + " place miner");

        helper.assertValueEqual(
            mannequinsOnBlock(helper).stream().map(LeaderMannequins::seat).toList(),
            List.of(Optional.of(new Seat("miner", 1))),
            "seats"
        );
        helper.succeed();
    }

    @GameTest
    public void placeFailsForUnknownCategory(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);

        final var result = executeAsAdmin(helper, player, LeadersCommand.NAME + " place missing");

        helper.assertValueEqual(result, 0, "command result");
        helper.assertValueEqual(mannequinsOnBlock(helper), List.of(), "mannequins");
        helper.succeed();
    }

    @GameTest
    public void removeRemovesLookedAtMannequin(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        executeAsAdmin(helper, player, LeadersCommand.NAME + " place miner");
        final var mannequin = mannequinsOnBlock(helper).getFirst();
        player.lookAt(EntityAnchorArgument.Anchor.EYES, mannequin.getBoundingBox().getCenter());

        final var result = executeAsAdmin(helper, player, LeadersCommand.NAME + " remove");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertTrue(mannequin.isRemoved(), "Mannequin wasn't removed");
        helper.succeed();
    }

    @GameTest
    public void setChangesLookedAtMannequinsSeat(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        executeAsAdmin(helper, player, LeadersCommand.NAME + " place miner 2");
        final var mannequin = mannequinsOnBlock(helper).getFirst();
        player.lookAt(EntityAnchorArgument.Anchor.EYES, mannequin.getBoundingBox().getCenter());

        final var result = executeAsAdmin(helper, player, LeadersCommand.NAME + " set monthly_miner 3");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(LeaderMannequins.seat(mannequin), Optional.of(new Seat("monthly_miner", 3)), "seat");
        helper.succeed();
    }

    @GameTest
    public void setDefaultsToFirstPlace(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        executeAsAdmin(helper, player, LeadersCommand.NAME + " place miner 2");
        final var mannequin = mannequinsOnBlock(helper).getFirst();
        player.lookAt(EntityAnchorArgument.Anchor.EYES, mannequin.getBoundingBox().getCenter());

        executeAsAdmin(helper, player, LeadersCommand.NAME + " set monthly_miner");

        helper.assertValueEqual(LeaderMannequins.seat(mannequin), Optional.of(new Seat("monthly_miner", 1)), "seat");
        helper.succeed();
    }

    @GameTest
    public void faceTurnsLookedAtMannequin(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);
        executeAsAdmin(helper, player, LeadersCommand.NAME + " place miner");
        final var mannequin = mannequinsOnBlock(helper).getFirst();
        final var east = helper.absoluteVec(new Vec3(4.5, 1, 2.5));
        player.snapTo(east.x, east.y, east.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, mannequin.getBoundingBox().getCenter());

        final var result = executeAsAdmin(helper, player, LeadersCommand.NAME + " face");

        helper.assertValueEqual(result, 1, "command result");
        helper.assertValueEqual(mannequin.getYRot(), -90f, "facing");
        helper.succeed();
    }

    @GameTest
    public void topIsForAnyone(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);

        final var result = execute(helper, player, LeadersCommand.NAME + " top miner");

        helper.assertValueEqual(result, 1, "command result");
        helper.succeed();
    }

    @GameTest
    public void topFailsForUnknownCategory(GameTestHelper helper) throws CommandSyntaxException {
        final var player = playerFacingBlock(helper);

        final var result = execute(helper, player, LeadersCommand.NAME + " top missing");

        helper.assertValueEqual(result, 0, "command result");
        helper.succeed();
    }

    @GameTest
    public void mannequinCommandsAreOnlyForAdmins(GameTestHelper helper) {
        final var player = playerFacingBlock(helper);

        for (final var command : List.of("place miner", "set miner", "face", "remove")) {
            try {
                execute(helper, player, LeadersCommand.NAME + " " + command);
                helper.fail("Non-admin could use: " + command);
            } catch (CommandSyntaxException e) {
                // Expected, as non-admins can't see the command
            }
        }

        helper.assertValueEqual(mannequinsOnBlock(helper), List.of(), "mannequins");
        helper.succeed();
    }
}
