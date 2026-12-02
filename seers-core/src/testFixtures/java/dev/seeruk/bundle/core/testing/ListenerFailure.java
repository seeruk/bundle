package dev.seeruk.bundle.core.testing;

/**
 * Thrown by a listener that fails on purpose in a test, as a broken listener in another mod might.
 */
public final class ListenerFailure extends RuntimeException {
    public ListenerFailure() {
        super("A listener failed on purpose, for a test");
    }
}
