package dev.seeruk.bundle.digest.lectern;

import net.minecraft.core.BlockPos;

/**
 * The outcome of making a Digest lectern an ordinary lectern again.
 */
public sealed interface UnmarkResult {
    // Success cases

    /**
     * An {@link UnmarkResult} returned when the lectern was made an ordinary lectern again.
     *
     * @param pos Where the lectern is.
     */
    record Unmarked(BlockPos pos) implements UnmarkResult {}

    // Failure cases
    sealed interface Failure extends UnmarkResult {}

    /**
     * A {@link Failure} returned when the player isn't looking at a Digest lectern within reach.
     */
    record NotLookingAtDigestLectern() implements Failure {}
}
