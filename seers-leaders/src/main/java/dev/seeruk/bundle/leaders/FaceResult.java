package dev.seeruk.bundle.leaders;

/**
 * The outcome of turning a leader mannequin to face a player.
 */
public sealed interface FaceResult {
    // Success cases

    /**
     * A {@link FaceResult} returned when the mannequin was turned.
     *
     * @param seat The seat it shows.
     */
    record Turned(Seat seat) implements FaceResult {}

    // Failure cases
    sealed interface Failure extends FaceResult {}

    /**
     * A {@link Failure} returned when the player isn't looking at a leader mannequin within reach.
     */
    record NotLookingAtLeaderMannequin() implements Failure {}
}
