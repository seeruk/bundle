package dev.seeruk.bundle.digest.lectern;

import dev.seeruk.bundle.digest.Archive;
import dev.seeruk.bundle.digest.DistributionConfig.Messages;
import dev.seeruk.bundle.digest.IssueSummary;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.NonNull;

import java.util.Map;

/**
 * A Digest lectern's screen for one player, showing them an issue on a page of their own. It's
 * Vanilla's lectern screen to the player, so no client mod is needed.
 */
public final class DigestLecternMenu extends LecternMenu {
    // How far past their reach a player can be and keep reading, as for Vanilla's lecterns
    private static final double REACH_BUFFER = 4;

    private final BlockPos pos;
    private final int number;
    private final ItemStack copy;
    private final int pages;
    private final int copiesPerPlayer;
    private final Messages messages;

    /**
     * @param containerId     The menu's ID for the player.
     * @param pos             Where the lectern is.
     * @param number          The number of the issue shown.
     * @param copy            The issue's book.
     * @param copiesPerPlayer How many copies of the issue each player can take, or 0 for as many
     *                        as they like.
     * @param messages        What players are told when they take the book.
     */
    DigestLecternMenu(
        int containerId,
        BlockPos pos,
        int number,
        ItemStack copy,
        int copiesPerPlayer,
        Messages messages
    ) {
        super(containerId, new SimpleContainer(copy.copy()), new SimpleContainerData(1));
        this.pos = pos;
        this.number = number;
        this.copy = copy;
        this.pages = copy.get(DataComponents.WRITTEN_BOOK_CONTENT).pages().size();
        this.copiesPerPlayer = copiesPerPlayer;
        this.messages = messages;
    }

    // Taking the book gives a copy, rather than taking the lectern's
    @Override
    public boolean clickMenuButton(@NonNull Player player, int buttonId) {
        if (buttonId != BUTTON_TAKE_BOOK || !(player instanceof ServerPlayer serverPlayer)) {
            return super.clickMenuButton(player, buttonId);
        }

        // Closed either way, so the message can be seen
        serverPlayer.sendOverlayMessage(takeCopy(serverPlayer));
        serverPlayer.closeContainer();
        return true;
    }

    // Gives the player a copy of the issue if it's still the latest, and they have copies left,
    // returning the feedback to send to the player
    private Component takeCopy(ServerPlayer player) {
        final var server = player.level().getServer();
        if (Archive.latest(server).map(IssueSummary::number).orElse(0) != number) {
            return messages.newerIssue().format(Map.of());
        }

        final var taken = Copies.taken(server, number, player.getUUID());
        if (copiesPerPlayer > 0 && taken >= copiesPerPlayer) {
            return withNumber(messages.outOfCopies());
        }

        // Dropped at their feet if their inventory is full
        player.getInventory().placeItemBackInInventory(copy.copy(), Prediction.SERVER_ONLY);
        Copies.recordTaken(server, number, player.getUUID());
        return withNumber(messages.tookCopy());
    }

    private Component withNumber(TextTemplate message) {
        return message.format(Map.of("number", Component.literal(String.valueOf(number))));
    }

    // Ignores clicks on the book's slot, which only a modified client can send, so the only way to
    // take the book is with `BUTTON_TAKE_BOOK`
    @Override
    public void clicked(int slotIndex, int buttonNum, @NonNull ContainerInput containerInput, @NonNull Player player) {}

    // Keeps the page within the book, as Vanilla's lectern does
    @Override
    public void setData(int id, int value) {
        super.setData(id, Mth.clamp(value, 0, pages - 1));
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isWithinBlockInteractionRange(pos, REACH_BUFFER) && DigestLecterns.isMarked(player.level(), pos);
    }
}
