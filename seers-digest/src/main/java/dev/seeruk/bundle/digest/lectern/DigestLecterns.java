package dev.seeruk.bundle.digest.lectern;

import dev.seeruk.bundle.digest.Archive;
import dev.seeruk.bundle.digest.DistributionConfig;
import dev.seeruk.bundle.digest.SeersDigest;
import dev.seeruk.bundle.digest.book.BookConfig;
import dev.seeruk.bundle.digest.book.DigestBooks;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Map;
import java.util.Optional;

/**
 * Lecterns that show the latest issue to anyone who uses them. Each one only remembers that it's a
 * Digest lectern.
 */
public final class DigestLecterns {
    private static final AttachmentType<Unit> MARKED = AttachmentRegistry.createPersistent(
        SeersDigest.id("lectern"),
        Unit.CODEC
    );

    private DigestLecterns() {}

    // Only here to make sure the class (and its attachment) is registered on mod initialization.
    public static void init() {}

    /**
     * Makes the lectern the player is looking at a Digest lectern, with a blank book on it, so
     * breaking it doesn't give anyone the issue.
     */
    public static MarkResult mark(ServerPlayer player, BookConfig book) {
        final var found = lecternInSight(player);
        if (found.isEmpty()) {
            return new MarkResult.NotLookingAtLectern();
        }

        final var lectern = found.get();
        if (lectern.hasAttached(MARKED)) {
            return new MarkResult.AlreadyMarked();
        }
        if (lectern.hasBook()) {
            return new MarkResult.HasBook();
        }

        lectern.setAttached(MARKED, Unit.INSTANCE);
        setBook(lectern, DigestBooks.blank(book));
        return new MarkResult.Marked(lectern.getBlockPos());
    }

    /**
     * Makes the Digest lectern the player is looking at an ordinary lectern again, without a book.
     */
    public static UnmarkResult unmark(ServerPlayer player) {
        final var found = lecternInSight(player).filter(lectern -> lectern.hasAttached(MARKED));
        if (found.isEmpty()) {
            return new UnmarkResult.NotLookingAtDigestLectern();
        }

        final var lectern = found.get();
        lectern.removeAttached(MARKED);
        setBook(lectern, ItemStack.EMPTY);
        return new UnmarkResult.Unmarked(lectern.getBlockPos());
    }

    public static boolean isMarked(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LecternBlockEntity lectern && lectern.hasAttached(MARKED);
    }

    /**
     * Shows the player the latest issue at the lectern, as it was published, or tells them
     * nothing's been published yet. They're told the same if the latest issue's book is missing,
     * until the server next starts and lays it out again.
     */
    public static void open(
        ServerPlayer player,
        BlockPos pos,
        DistributionConfig distribution
    ) {
        final var server = player.level().getServer();
        final var latest = Archive.latest(server);
        final var copy = latest.flatMap(found -> DigestBooks.copy(server, found.number()));
        if (copy.isEmpty()) {
            player.sendOverlayMessage(distribution.messages().nothingPublished().format(Map.of()));
            return;
        }

        final var number = latest.get().number();
        player.openMenu(new SimpleMenuProvider(
            (containerId, inventory, opener) -> new DigestLecternMenu(
                containerId,
                pos,
                number,
                copy.get(),
                distribution.copiesPerPlayer(),
                distribution.messages()
            ),
            Component.translatable("container.lectern")
        ));
    }

    private static Optional<LecternBlockEntity> lecternInSight(ServerPlayer player) {
        if (!(player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit)
            || hit.getType() == HitResult.Type.MISS) {
            return Optional.empty();
        }
        if (!(player.level().getBlockEntity(hit.getBlockPos()) instanceof LecternBlockEntity lectern)) {
            return Optional.empty();
        }
        return Optional.of(lectern);
    }

    // Puts the book on the lectern, or takes its book off if it's empty, as Vanilla does
    private static void setBook(LecternBlockEntity lectern, ItemStack book) {
        lectern.setBook(book);
        LecternBlock.resetBookState(
            null,
            lectern.getLevel(),
            lectern.getBlockPos(),
            lectern.getBlockState(),
            !book.isEmpty()
        );
    }
}
