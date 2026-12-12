package dev.seeruk.bundle.metronome;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemoryLayout.PathElement;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

/**
 * A macOS kernel timer that goes off once each time it's set, and on time. macOS delays most timers
 * to save power, including the ones behind Java's timed waits, but not ones marked as critical.
 *
 * <p>One thread can set the timer while another waits for it, but two threads must not do the same
 * one at once. A timer's never closed, so it should be kept for as long as the game runs.
 */
final class KernelTimer {
    // From macOS's <sys/event.h> and <sys/errno.h>
    private static final short EVFILT_TIMER = -7;
    private static final short EV_ADD = 0x1;
    private static final short EV_ONESHOT = 0x10;
    private static final int NOTE_NSECONDS = 0x4;
    private static final int NOTE_CRITICAL = 0x20;
    private static final int EINTR = 4;

    // `struct kevent64_s`
    private static final StructLayout EVENT = MemoryLayout.structLayout(
        JAVA_LONG.withName("ident"),
        JAVA_SHORT.withName("filter"),
        JAVA_SHORT.withName("flags"),
        JAVA_INT.withName("fflags"),
        JAVA_LONG.withName("data"),
        JAVA_LONG.withName("udata"),
        MemoryLayout.sequenceLayout(2, JAVA_LONG).withName("ext")
    );
    private static final VarHandle FILTER = EVENT.varHandle(PathElement.groupElement("filter"));
    private static final VarHandle FLAGS = EVENT.varHandle(PathElement.groupElement("flags"));
    private static final VarHandle FFLAGS = EVENT.varHandle(PathElement.groupElement("fflags"));
    private static final VarHandle DATA = EVENT.varHandle(PathElement.groupElement("data"));

    private static final StructLayout CALL_STATE = Linker.Option.captureStateLayout();
    private static final VarHandle ERRNO = CALL_STATE.varHandle(PathElement.groupElement("errno"));

    private final MethodHandle kevent64;
    private final int queue;

    // Setting and waiting happen on different threads, so each has its own memory
    private final MemorySegment timer = Arena.global().allocate(EVENT);
    private final MemorySegment setState = Arena.global().allocate(CALL_STATE);
    private final MemorySegment wentOff = Arena.global().allocate(EVENT);
    private final MemorySegment waitState = Arena.global().allocate(CALL_STATE);

    /**
     * Makes a timer, which isn't set yet.
     *
     * @throws IOException      If macOS doesn't let us have one.
     * @throws RuntimeException If native calls aren't allowed, or macOS doesn't have the functions.
     */
    KernelTimer() throws IOException {
        final var linker = Linker.nativeLinker();
        final var functions = linker.defaultLookup();
        final var captureErrno = Linker.Option.captureCallState("errno");

        final var kqueue = linker.downcallHandle(
            functions.findOrThrow("kqueue"),
            FunctionDescriptor.of(JAVA_INT),
            captureErrno
        );
        kevent64 = linker.downcallHandle(
            functions.findOrThrow("kevent64"),
            FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS),
            captureErrno
        );

        queue = createQueue(kqueue);

        FILTER.set(timer, 0L, EVFILT_TIMER);
        FLAGS.set(timer, 0L, (short) (EV_ADD | EV_ONESHOT));
        FFLAGS.set(timer, 0L, NOTE_NSECONDS | NOTE_CRITICAL);
    }

    /**
     * Sets the timer to go off after {@code nanos}, forgetting the last time if it was already set.
     */
    void set(long nanos) throws IOException {
        DATA.set(timer, 0L, nanos);
        if (kevent64(setState, timer, 1, MemorySegment.NULL, 0) < 0) {
            throw failure("set the timer", setState);
        }
    }

    /**
     * Waits for the timer to go off, however long that takes.
     */
    void await() throws IOException {
        while (kevent64(waitState, MemorySegment.NULL, 0, wentOff, 1) < 0) {
            // Signals can interrupt the wait (e.g. a profiler's), which doesn't mean it's failed
            if (errno(waitState) != EINTR) {
                throw failure("wait for the timer", waitState);
            }
        }
    }

    private int createQueue(MethodHandle kqueue) throws IOException {
        final int created;
        try {
            created = (int) kqueue.invokeExact(setState);
        } catch (Throwable e) {
            throw new IllegalStateException("Couldn't call kqueue", e);
        }

        if (created < 0) {
            throw failure("create a kernel queue", setState);
        }
        return created;
    }

    private int kevent64(
        MemorySegment state,
        MemorySegment changes,
        int changeCount,
        MemorySegment events,
        int eventCount
    ) {
        try {
            return (int) kevent64.invokeExact(
                state,
                queue,
                changes,
                changeCount,
                events,
                eventCount,
                0,
                MemorySegment.NULL
            );
        } catch (Throwable e) {
            throw new IllegalStateException("Couldn't call kevent64", e);
        }
    }

    private static IOException failure(String action, MemorySegment state) {
        return new IOException("Couldn't %s (errno %d)".formatted(action, errno(state)));
    }

    private static int errno(MemorySegment state) {
        return (int) ERRNO.get(state, 0L);
    }
}
