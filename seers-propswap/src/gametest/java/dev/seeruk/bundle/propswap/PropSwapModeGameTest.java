package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.core.testing.TestPlayers;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;

import java.util.List;

import static dev.seeruk.bundle.propswap.PropSwapFixtures.MESSAGES;
import static dev.seeruk.bundle.core.testing.TestPlayers.takeSystemMessages;
import static dev.seeruk.bundle.propswap.PropSwapFixtures.player;

public class PropSwapModeGameTest {
    @GameTest
    public void turnsItselfOffWhenIdle(GameTestHelper helper) {
        final var player = player(helper, Items.IRON_AXE);
        final var now = helper.getLevel().getServer().getTickCount();

        PropSwapMode.expireIfIdle(player, now + PropSwapMode.IDLE_TICKS - 1, MESSAGES);
        helper.assertTrue(PropSwapMode.isEnabled(player), "Turned off too early");

        PropSwapMode.expireIfIdle(player, now + PropSwapMode.IDLE_TICKS, MESSAGES);
        helper.assertFalse(PropSwapMode.isEnabled(player), "Didn't turn off");
        helper.succeed();
    }

    @GameTest
    public void tellsThePlayerHowLongUntilItTurnedItselfOff(GameTestHelper helper) {
        // Vanilla's mock player doesn't keep what it's told, so this uses one that does
        final var player = TestPlayers.player(helper);
        PropSwapMode.enable(player);

        PropSwapMode.expireIfIdle(player, helper.getLevel().getServer().getTickCount() + PropSwapMode.IDLE_TICKS, MESSAGES);

        helper.assertValueEqual(
            takeSystemMessages(player),
            List.of("PropSwap disabled after 5 minutes without use"),
            "messages"
        );
        helper.succeed();
    }

    @GameTest
    public void usingPropSwapDoesNotEnableIt(GameTestHelper helper) {
        final var player = player(helper, Items.IRON_AXE);
        PropSwapMode.disable(player);

        PropSwapMode.touch(player);

        helper.assertFalse(PropSwapMode.isEnabled(player), "Using it enabled it");
        helper.succeed();
    }
}
