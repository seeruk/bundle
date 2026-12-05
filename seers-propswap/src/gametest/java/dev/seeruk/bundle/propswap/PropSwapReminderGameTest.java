package dev.seeruk.bundle.propswap;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Optional;

import static dev.seeruk.bundle.propswap.PropSwapFixtures.MESSAGES;
import static dev.seeruk.bundle.propswap.PropSwapFixtures.player;

public class PropSwapReminderGameTest {
    @GameTest
    public void remindsWhileEnabledAndHoldingATool(GameTestHelper helper) {
        final var player = player(helper, Items.IRON_AXE);

        helper.assertValueEqual(
            PropSwapReminder.message(player, MESSAGES).map(Component::getString),
            Optional.of("PropSwap enabled"),
            "reminder"
        );
        helper.succeed();
    }

    @GameTest
    public void remindsWithAToolInTheOffHand(GameTestHelper helper) {
        final var player = player(helper, Items.STICK);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SHOVEL));

        helper.assertTrue(PropSwapReminder.message(player, MESSAGES).isPresent(), "No reminder with a tool in the off hand");
        helper.succeed();
    }

    @GameTest
    public void onlyRemindsWhileEnabledAndHoldingATool(GameTestHelper helper) {
        final var player = player(helper, Items.STICK);
        helper.assertTrue(PropSwapReminder.message(player, MESSAGES).isEmpty(), "Reminded without a tool");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        PropSwapMode.disable(player);

        helper.assertTrue(PropSwapReminder.message(player, MESSAGES).isEmpty(), "Reminded while disabled");
        helper.succeed();
    }
}
