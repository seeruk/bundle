package dev.seeruk.bundle.digest.lectern;

import net.minecraft.core.BlockPos;

/**
 * The outcome of making a lectern a Digest lectern.
 */
public sealed interface MarkResult {
    // Success cases

    /**
     * A {@link MarkResult} returned when the lectern was made a Digest lectern.
     *
     * @param pos Where the lectern is.
     */
    record Marked(BlockPos pos) implements MarkResult {}

    // Failure cases
    sealed interface Failure extends MarkResult {}

    /**
     * A {@link Failure} returned when the player isn't looking at a lectern within reach.
     */
    record NotLookingAtLectern() implements Failure {}

    /**
     * A {@link Failure} returned when the lectern is already a Digest lectern.
     */
    record AlreadyMarked() implements Failure {}

    /**
     * A {@link Failure} returned when the lectern has a book on it, which would be lost.
     */
    record HasBook() implements Failure {}
}
