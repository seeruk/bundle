package dev.seeruk.bundle.metronome;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.concurrent.locks.LockSupport;

import static dev.seeruk.bundle.metronome.SeersMetronome.LOGGER;

/**
 * Wakes threads up from timed waits on time, where macOS would let the waits run over to save power.
 */
public final class Alarm {
    // The thread being woken up still waits as it would without an alarm, rather than in a native
    // call. That way, everything else that wakes it up works as usual (e.g. new tasks), and if the
    // alarm ever fails, the wait still ends by itself, just late.

    private final KernelTimer timer;
    // Weak, as a stopped server's thread would otherwise keep its whole world in memory
    private volatile WeakReference<Thread> sleeper = new WeakReference<>(null);
    private volatile boolean failed;

    private Alarm(KernelTimer timer) {
        this.timer = timer;
    }

    /**
     * Makes an alarm, and starts the thread it wakes others up from. That thread runs for as long as
     * the game does.
     *
     * @throws IOException      If macOS doesn't let us have a timer.
     * @throws RuntimeException If native calls aren't allowed, or macOS doesn't have the functions.
     */
    public static Alarm start() throws IOException {
        final var alarm = new Alarm(new KernelTimer());
        Thread.ofPlatform().name("Seer's Metronome").daemon().start(alarm::wakeSleepers);
        return alarm;
    }

    /**
     * Unparks the current thread after {@code nanos}, if there's any time to wait. The thread should
     * park straight after this, and must check whether it's done waiting when it wakes up, as it can
     * be unparked early. It must also limit how long it parks for, in case the alarm has failed.
     *
     * <p>There's only one alarm to set, so setting it again forgets the last time, and whichever
     * thread set it.
     */
    public synchronized void wakeAfter(long nanos) {
        if (nanos <= 0 || failed) {
            return;
        }

        sleeper = new WeakReference<>(Thread.currentThread());
        try {
            timer.set(nanos);
        } catch (IOException | RuntimeException e) {
            fail(e);
        }
    }

    private void wakeSleepers() {
        try {
            while (!failed) {
                timer.await();
                LockSupport.unpark(sleeper.get());
            }
        } catch (IOException | RuntimeException e) {
            fail(e);
        }
    }

    private void fail(Exception e) {
        failed = true;
        LOGGER.warn("The alarm stopped working, so ticks might start late until the next restart", e);
    }
}
