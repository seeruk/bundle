package dev.seeruk.bundle.leaders;

/**
 * The outcome of changing which seat a leader mannequin shows.
 */
public sealed interface SetResult {
    // Success cases

    /**
     * A {@link SetResult} returned when the mannequin's seat was changed.
     *
     * @param before The seat it showed before.
     * @param seat   The seat it shows now.
     */
    record Set(Seat before, Seat seat) implements SetResult {}

    // Failure cases
    sealed interface Failure extends SetResult {}

    /**
     * A {@link Failure} returned when there's no category with the seat's category ID.
     *
     * @param category The category ID that was given.
     */
    record UnknownCategory(String category) implements Failure {}

    /**
     * A {@link Failure} returned when the player isn't looking at a leader mannequin within reach.
     */
    record NotLookingAtLeaderMannequin() implements Failure {}
}
