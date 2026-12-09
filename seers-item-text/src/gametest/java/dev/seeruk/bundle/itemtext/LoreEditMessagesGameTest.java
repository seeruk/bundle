package dev.seeruk.bundle.itemtext;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.util.List;

import static dev.seeruk.bundle.itemtext.ItemTextFixtures.CONFIG;
import static dev.seeruk.bundle.itemtext.LoreFixtures.literals;

public class LoreEditMessagesGameTest {
    @GameTest
    public void numbersEachLineOfTheEditedLore(GameTestHelper helper) {
        final var result = new LoreEditResult.Edited(List.of(), literals("First", "Second"));

        helper.assertValueEqual(
            LoreEditMessages.of(result, CONFIG.messages().lore()).getString(),
            "Lore updated:\n1: First\n2: Second",
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void saysThereIsNoLoreLeft(GameTestHelper helper) {
        final var result = new LoreEditResult.Edited(literals("First"), List.of());

        helper.assertValueEqual(
            LoreEditMessages.of(result, CONFIG.messages().lore()).getString(),
            "Lore updated:\nNo lore",
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void saysHowManyLinesAreAllowed(GameTestHelper helper) {
        final var result = new LoreEditResult.MaxLinesExceeded(10, 11);

        helper.assertValueEqual(
            LoreEditMessages.of(result, CONFIG.messages().lore()).getString(),
            "Lore can't be more than 10 lines (yours is 11)",
            "message"
        );
        helper.succeed();
    }

    @GameTest
    public void saysHowManyAccentsAreAllowed(GameTestHelper helper) {
        helper.assertValueEqual(
            LoreEditMessages.of(new LoreEditResult.TooManyMarks(2), CONFIG.messages().lore()).getString(),
            "Lore can't have more than 2 accents on one character",
            "message"
        );
        helper.succeed();
    }
}
