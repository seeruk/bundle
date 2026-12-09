package dev.seeruk.bundle.itemtext;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Optional;

import static dev.seeruk.bundle.itemtext.ItemTextFixtures.CONFIG;
import static dev.seeruk.bundle.itemtext.NameFixtures.withName;

public class NameEditMessagesGameTest {
    @GameTest
    public void showsTheItemsNewName(GameTestHelper helper) {
        final var result = new NameEditResult.Edited(Optional.empty(), Optional.of(Component.literal("Sword")));

        helper.assertValueEqual(
            NameEditMessages.of(result, withName("Sword"), CONFIG.messages().name()).getString(),
            "Name updated:\nSword",
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void saysHowLongANameCanBe(GameTestHelper helper) {
        final var result = new NameEditResult.MaxLengthExceeded(50, Component.literal("a".repeat(51)));

        helper.assertValueEqual(
            NameEditMessages.of(result, new ItemStack(Items.STICK), CONFIG.messages().name()).getString(),
            "New name cannot be longer than 50 characters (yours is 51)",
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void saysHowManyAccentsAreAllowed(GameTestHelper helper) {
        helper.assertValueEqual(
            NameEditMessages.of(
                new NameEditResult.TooManyMarks(2),
                new ItemStack(Items.STICK),
                CONFIG.messages().name()
            ).getString(),
            "New name cannot have more than 2 accents on one character",
            "message"
        );
        helper.succeed();
    }
}
