package dev.seeruk.bundle.afk;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.entity.player.Input;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class ActivityGameTest {
    @GameTest
    public void lookingAroundCounts(GameTestHelper helper) {
        final var player = player(helper);
        final var before = player.getLastActionTime();

        // A tick later, so a new action happens at a different time
        helper.runAfterDelay(
            1, () -> {
                player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Rot(
                    player.getYRot() + 10,
                    player.getXRot(),
                    true,
                    false
                ));

                helper.assertTrue(player.getLastActionTime() != before, "Looking around didn't count");
                helper.succeed();
            }
        );
    }

    @GameTest
    public void sameRotationTurnedFullCircleDoesntCount(GameTestHelper helper) {
        final var player = player(helper);
        player.setYRot(10); // So adding 360 isn't rounded
        final var before = player.getLastActionTime();

        // A tick later, so a new action would happen at a different time
        helper.runAfterDelay(
            1, () -> {
                player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Rot(
                    370,
                    player.getXRot(),
                    true,
                    false
                ));

                helper.assertValueEqual(player.getLastActionTime(), before, "last action time");
                helper.succeed();
            }
        );
    }

    @GameTest
    public void beingMovedDoesntCount(GameTestHelper helper) {
        final var player = player(helper);
        final var before = player.getLastActionTime();
        final var to = player.position().add(0.1, 0, 0);

        helper.runAfterDelay(
            1, () -> {
                player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(to, true, false));

                helper.assertValueEqual(player.position(), to, "position");
                helper.assertValueEqual(player.getLastActionTime(), before, "last action time");
                helper.succeed();
            }
        );
    }

    @GameTest
    public void movingWithHeldInputCounts(GameTestHelper helper) {
        final var player = player(helper);
        player.connection.handlePlayerInput(new ServerboundPlayerInputPacket(
            new Input(true, false, false, false, false, false, false)
        ));
        final var before = player.getLastActionTime();
        final var to = player.position().add(0.1, 0, 0);

        helper.runAfterDelay(1, () -> {
            player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(to, true, false));

            helper.assertValueEqual(player.position(), to, "position");
            helper.assertTrue(player.getLastActionTime() != before, "Moving with held input didn't count");
            helper.succeed();
        });
    }
}
