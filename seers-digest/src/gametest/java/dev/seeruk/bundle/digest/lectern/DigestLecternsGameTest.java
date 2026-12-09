package dev.seeruk.bundle.digest.lectern;

import dev.seeruk.bundle.digest.Archive;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

import static dev.seeruk.bundle.digest.DigestFixtures.LECTERN;
import static dev.seeruk.bundle.digest.DigestFixtures.book;
import static dev.seeruk.bundle.digest.DigestFixtures.distribution;
import static dev.seeruk.bundle.digest.DigestFixtures.forgetBook;
import static dev.seeruk.bundle.digest.DigestFixtures.playerFacingLectern;
import static dev.seeruk.bundle.digest.DigestFixtures.publish;

public class DigestLecternsGameTest {
    // The archive is shared by every test, so each test publishes its own issue, and only opens
    // lecterns straight after, before another test can publish one

    private static LecternBlockEntity lectern(GameTestHelper helper) {
        return helper.getBlockEntity(LECTERN, LecternBlockEntity.class);
    }

    // Marks the lectern the player's looking at, and opens it for them, returning its menu
    private static LecternMenu open(GameTestHelper helper, ServerPlayer player, int copiesPerPlayer) {
        DigestLecterns.open(player, helper.absolutePos(LECTERN), distribution(copiesPerPlayer, true));
        return (LecternMenu) player.containerMenu;
    }

    private static WrittenBookContent content(ItemStack stack) {
        return stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
    }

    // How many written books the player has
    private static int books(ServerPlayer player) {
        return player.getInventory().getNonEquipmentItems().stream()
            .filter(stack -> stack.is(Items.WRITTEN_BOOK))
            .mapToInt(ItemStack::getCount)
            .sum();
    }

    @GameTest
    public void markingPutsABlankBookOnTheLectern(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);

        helper.assertTrue(DigestLecterns.mark(player, book()) instanceof MarkResult.Marked, "Lectern not marked");
        helper.assertTrue(
            DigestLecterns.isMarked(helper.getLevel(), helper.absolutePos(LECTERN)),
            "Lectern not marked"
        );
        final var content = content(lectern(helper).getBook());
        helper.assertValueEqual(content.title().raw(), "Test Digest", "title");
        helper.assertValueEqual(content.pages().size(), 0, "pages");
        helper.succeed();
    }

    @GameTest
    public void markingRefusesLecternsWithABook(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        lectern(helper).setBook(new ItemStack(Items.WRITABLE_BOOK));

        helper.assertTrue(
            DigestLecterns.mark(player, book()) instanceof MarkResult.HasBook,
            "Lectern with a book marked"
        );
        helper.assertTrue(lectern(helper).getBook().is(Items.WRITABLE_BOOK), "Lectern's book replaced");
        helper.succeed();
    }

    @GameTest
    public void markingRefusesDigestLecterns(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());

        helper.assertTrue(
            DigestLecterns.mark(player, book()) instanceof MarkResult.AlreadyMarked,
            "Lectern marked twice"
        );
        helper.succeed();
    }

    @GameTest
    public void unmarkingRemovesTheMarkAndTheBook(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());

        helper.assertTrue(DigestLecterns.unmark(player) instanceof UnmarkResult.Unmarked, "Lectern not unmarked");
        helper.assertFalse(
            DigestLecterns.isMarked(helper.getLevel(), helper.absolutePos(LECTERN)),
            "Lectern still marked"
        );
        helper.assertFalse(lectern(helper).hasBook(), "Lectern still has a book");
        helper.succeed();
    }

    @GameTest
    public void usingALecternOpensTheLatestIssue(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());
        final var number = publish(helper, player);

        final var pos = helper.absolutePos(LECTERN);
        player.gameMode.useItemOn(
            player,
            helper.getLevel(),
            ItemStack.EMPTY,
            InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)
        );

        if (!(player.containerMenu instanceof DigestLecternMenu menu)) {
            throw helper.assertionException("Lectern didn't open");
        }
        // The tests' book config isn't the server's, so a match shows it wasn't laid out again
        helper.assertValueEqual(
            Optional.of(content(menu.getBook())),
            Archive.book(helper.getLevel().getServer(), number),
            "book"
        );
        helper.succeed();
    }

    @GameTest
    public void takingTheBookGivesACopyAndLeavesTheLecternsBook(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());
        final var number = publish(helper, player);

        open(helper, player, 1).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);

        final var copy = player.getInventory().getNonEquipmentItems().stream()
            .filter(stack -> stack.is(Items.WRITTEN_BOOK))
            .findFirst()
            .orElseThrow(() -> helper.assertionException("No copy given"));
        helper.assertValueEqual(content(copy).title().raw(), "Test Digest #" + number, "copy's title");
        helper.assertValueEqual(content(lectern(helper).getBook()).title().raw(), "Test Digest", "lectern's book");
        helper.assertTrue(player.containerMenu == player.inventoryMenu, "Lectern still open");
        helper.succeed();
    }

    @GameTest
    public void takingTheBookStopsAtTheCopiesAllowed(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());
        publish(helper, player);

        open(helper, player, 1).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);
        open(helper, player, 1).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);

        helper.assertValueEqual(books(player), 1, "copies");
        helper.succeed();
    }

    @GameTest
    public void takingTheBookHasNoLimitWithZeroCopies(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());
        publish(helper, player);

        open(helper, player, 0).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);
        open(helper, player, 0).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);
        open(helper, player, 0).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);

        helper.assertValueEqual(books(player), 3, "copies");
        helper.succeed();
    }

    @GameTest
    public void aNewIssueCanBeTakenAfterTheLast(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());

        publish(helper, player);
        open(helper, player, 1).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);
        publish(helper, player);
        open(helper, player, 1).clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);

        helper.assertValueEqual(books(player), 2, "copies");
        helper.succeed();
    }

    @GameTest
    public void theBooksSlotCantBeClickedOn(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());
        publish(helper, player);

        final var menu = open(helper, player, 1);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);

        helper.assertValueEqual(books(player), 0, "copies");
        helper.assertTrue(menu.getCarried().isEmpty(), "Player picked up the book");
        helper.succeed();
    }

    @GameTest
    public void takingTheBookRefusesIssuesThatAreNoLongerTheLatest(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());
        publish(helper, player);

        final var menu = open(helper, player, 0);
        publish(helper, player);
        menu.clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK);

        helper.assertValueEqual(books(player), 0, "copies");
        helper.succeed();
    }

    @GameTest
    public void lecternsDontOpenWhenTheLatestIssuesBookIsMissing(GameTestHelper helper) {
        final var player = playerFacingLectern(helper);
        DigestLecterns.mark(player, book());
        forgetBook(helper, publish(helper, player));

        DigestLecterns.open(player, helper.absolutePos(LECTERN), distribution(1, true));

        helper.assertTrue(player.containerMenu == player.inventoryMenu, "Lectern opened");
        helper.succeed();
    }
}
