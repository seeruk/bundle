package dev.seeruk.bundle.discord;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;

public class JoinTimesGameTest {
    @GameTest
    public void joiningIsRecordedAndLeavingForgetsIt(GameTestHelper helper) {
        final var player = player(helper);

        helper.assertTrue(JoinTimes.connectedFor(player).isPresent(), "Joining should be recorded");

        player.connection.disconnect(Component.literal("Left the game"));

        helper.assertTrue(JoinTimes.connectedFor(player).isEmpty(), "Leaving should forget when they joined");
        helper.succeed();
    }
}
