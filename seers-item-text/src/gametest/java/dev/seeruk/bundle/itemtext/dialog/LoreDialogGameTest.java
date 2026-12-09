package dev.seeruk.bundle.itemtext.dialog;

import dev.seeruk.bundle.itemtext.ItemTextConfig;
import dev.seeruk.bundle.itemtext.LoreEditor;
import dev.seeruk.bundle.itemtext.LoreInput;
import dev.seeruk.bundle.text.TextTemplate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.util.List;
import java.util.Optional;

import static dev.seeruk.bundle.core.testing.TestPlayers.player;
import static dev.seeruk.bundle.itemtext.ItemTextFixtures.CONFIG;
import static dev.seeruk.bundle.itemtext.LoreFixtures.literals;
import static dev.seeruk.bundle.itemtext.LoreFixtures.withLore;

public class LoreDialogGameTest {
    @GameTest
    public void savingSetsTheHeldItemsLore(GameTestHelper helper) {
        final var player = holding(player(helper), new ItemStack(Items.NETHERITE_SWORD));
        final var input = "<red>Testing 1\nTesting 2</red>";

        save(player, input);

        helper.assertValueEqual(
            plain(LoreEditor.lines(player.getMainHandItem())),
            List.of("Testing 1", "Testing 2"),
            "lore"
        );
        helper.assertValueEqual(LoreInput.get(player.getMainHandItem()), Optional.of(input), "remembered input");
        helper.succeed();
    }

    @GameTest
    public void savingInvalidLoreChangesNothing(GameTestHelper helper) {
        final var player = holding(player(helper), withLore("Testing"));

        save(player, "Testing\n".repeat(LoreEditor.MAX_LINES + 1));

        helper.assertValueEqual(LoreEditor.lines(player.getMainHandItem()), literals("Testing"), "lore");
        helper.succeed();
    }

    @GameTest
    public void savingTooMuchTextChangesNothing(GameTestHelper helper) {
        final var player = holding(player(helper), withLore("Testing"));

        save(player, "a".repeat(LoreDialog.MAX_INPUT_LENGTH + 1));

        helper.assertValueEqual(LoreEditor.lines(player.getMainHandItem()), literals("Testing"), "lore");
        helper.succeed();
    }

    @GameTest
    public void savingWithoutTheLoreChangesNothing(GameTestHelper helper) {
        final var player = holding(player(helper), withLore("Testing"));

        player.connection.handleCustomClickAction(new ServerboundCustomClickActionPacket(
            LoreDialog.SAVE_ACTION,
            Optional.of(new CompoundTag())
        ));

        helper.assertValueEqual(LoreEditor.lines(player.getMainHandItem()), literals("Testing"), "lore");
        helper.succeed();
    }

    @GameTest
    public void spectatorsCantSave(GameTestHelper helper) {
        final var player = holding(player(helper), withLore("Testing"));
        player.setGameMode(GameType.SPECTATOR);

        save(player, "Changed");

        helper.assertValueEqual(LoreEditor.lines(player.getMainHandItem()), literals("Testing"), "lore");
        helper.succeed();
    }

    @GameTest
    public void dialogIsFilledWithTheTextCutDownToFit(GameTestHelper helper) {
        helper.assertValueEqual(initialText(LoreDialog.create("Testing", Optional.empty(), CONFIG.loreDialog())), "Testing", "initial text");

        final var tooLong = "a".repeat(LoreDialog.MAX_INPUT_LENGTH + 1);
        helper.assertValueEqual(
            initialText(LoreDialog.create(tooLong, Optional.empty(), CONFIG.loreDialog())).length(),
            LoreDialog.MAX_INPUT_LENGTH,
            "initial text length"
        );
        helper.succeed();
    }

    @GameTest
    public void dialogTextIsNotCutInsideAnEmoji(GameTestHelper helper) {
        // The emoji is two UTF-16 units, so the limit falls between them
        final var text = "a".repeat(LoreDialog.MAX_INPUT_LENGTH - 1) + "😀";

        helper.assertValueEqual(
            initialText(LoreDialog.create(text, Optional.empty(), CONFIG.loreDialog())),
            "a".repeat(LoreDialog.MAX_INPUT_LENGTH - 1),
            "initial text"
        );
        helper.succeed();
    }

    @GameTest
    public void dialogUsesTheConfiguredText(GameTestHelper helper) {
        final var text = new ItemTextConfig.LoreDialogText(
            TextTemplate.parse("Title"),
            TextTemplate.parse("Input"),
            TextTemplate.parse("Save"),
            TextTemplate.parse("Hint"),
            TextTemplate.parse("Not as written")
        );

        final var dialog = LoreDialog.create("Testing", Optional.empty(), text);

        helper.assertValueEqual(dialog.common().title().getString(), "Title", "title");
        helper.assertValueEqual(
            dialog.common().body().stream().map(body -> ((PlainMessage) body).contents().getString()).toList(),
            List.of("Hint"),
            "body"
        );
        helper.assertValueEqual(inputControl(dialog).label().getString(), "Input", "input label");
        helper.assertValueEqual(
            ((ConfirmationDialog) dialog).yesButton().button().label().getString(),
            "Save",
            "save button"
        );
        helper.succeed();
    }

    private static String initialText(Dialog dialog) {
        return inputControl(dialog).initial();
    }

    private static TextInput inputControl(Dialog dialog) {
        return dialog.common().inputs().stream()
            .filter(input -> input.key().equals(LoreDialog.INPUT))
            .findFirst()
            .map(input -> (TextInput) input.control())
            .orElseThrow();
    }

    private static ServerPlayer holding(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return player;
    }

    // What the player's client sends when they press Save
    private static void save(ServerPlayer player, String input) {
        final var payload = new CompoundTag();
        payload.putString(LoreDialog.INPUT, input);
        player.connection.handleCustomClickAction(new ServerboundCustomClickActionPacket(
            LoreDialog.SAVE_ACTION,
            Optional.of(payload)
        ));
    }

    private static List<String> plain(List<Component> lines) {
        return lines.stream().map(Component::getString).toList();
    }
}
