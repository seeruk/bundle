package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.propswap.swap.SwapMessage;
import dev.seeruk.bundle.text.TextTemplate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class SwapMessagesGameTest {
    private static final PropSwapConfig.Messages MESSAGES = new PropSwapConfig.Messages(
        TextTemplate.parse("Reminder"),
        TextTemplate.parse("Enabled"),
        TextTemplate.parse("Disabled"),
        TextTemplate.parse("Idle for ${minutes}"),
        TextTemplate.parse("Wall needs something"),
        TextTemplate.parse("Bed needed: ${bed}"),
        TextTemplate.parse("Split")
    );

    @GameTest
    public void tellsChangesAsTheDebugStickDoes(GameTestHelper helper) {
        helper.assertValueEqual(
            SwapMessages.text(new SwapMessage.Changed("lit", "true"), MESSAGES),
            Component.translatable("item.minecraft.debug_stick.update", "lit", "true"),
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void tellsWallsNeedAPostOrSideWithTheConfiguredMessage(GameTestHelper helper) {
        helper.assertValueEqual(
            SwapMessages.text(new SwapMessage.WallNeedsPostOrSide(), MESSAGES).getString(),
            "Wall needs something",
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void namesTheBedNeededToSplitOne(GameTestHelper helper) {
        final var bed = Items.BED.pick(DyeColor.RED);

        helper.assertValueEqual(
            SwapMessages.text(new SwapMessage.BedNeeded(bed), MESSAGES).getString(),
            "Bed needed: " + new ItemStack(bed).getHoverName().getString(),
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void tellsBedsAreSplitWithTheConfiguredMessage(GameTestHelper helper) {
        helper.assertValueEqual(SwapMessages.text(new SwapMessage.BedSplit(), MESSAGES).getString(), "Split", "message");
        helper.succeed();
    }
}
