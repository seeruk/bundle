package dev.seeruk.bundle.metronome;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledOnOs(OS.MAC)
@Timeout(30)
public class AlarmTest {
    // Most of these park without a time limit, so only the alarm (or the test) can end the wait. If
    // the wait never ends, the test times out.

    private static final Duration SHORT = Duration.ofMillis(20);
    private static final Duration LONG = Duration.ofMillis(200);
    private static final Duration LONGER = Duration.ofMillis(400);
    private static final Duration NEVER = Duration.ofHours(1);

    private static Alarm alarm;

    @BeforeAll
    static void startAlarm() throws IOException {
        alarm = Alarm.start();
    }

    // A thread that's been unparked early doesn't wait the next time it parks, so this makes sure
    // that nothing's left over from the last test
    @BeforeEach
    void useUpWakeUp() {
        LockSupport.parkNanos(1);
    }

    @Test
    void wakesTheThreadThatSetIt() {
        final var started = System.nanoTime();
        alarm.wakeAfter(SHORT.toNanos());
        LockSupport.park();

        assertTrue(since(started).compareTo(SHORT) >= 0);
    }

    @Test
    void wakesAThreadThatParksAfterItWentOff() throws InterruptedException {
        alarm.wakeAfter(SHORT.toNanos());
        Thread.sleep(LONG);
        LockSupport.park();
    }

    @Test
    void settingItAgainSoonerWakesSooner() {
        alarm.wakeAfter(NEVER.toNanos());
        alarm.wakeAfter(SHORT.toNanos());
        LockSupport.park();
    }

    @Test
    void settingItAgainLaterForgetsTheLastTime() {
        final var started = System.nanoTime();
        alarm.wakeAfter(LONG.toNanos());
        alarm.wakeAfter(LONGER.toNanos());
        LockSupport.park();

        assertTrue(since(started).compareTo(LONGER) >= 0);
    }

    @Test
    void otherThreadsCanWakeTheThreadSooner() {
        final var sleeper = Thread.currentThread();
        alarm.wakeAfter(NEVER.toNanos());
        CompletableFuture.runAsync(() -> LockSupport.unpark(sleeper));
        LockSupport.park();
    }

    @Test
    void interruptsWakeTheThreadSooner() {
        final var sleeper = Thread.currentThread();
        alarm.wakeAfter(NEVER.toNanos());
        CompletableFuture.runAsync(sleeper::interrupt);
        LockSupport.park();

        // This also clears the interrupt, so it doesn't end other tests' waits
        assertTrue(Thread.interrupted());
    }

    @Test
    void doesNothingWithoutTimeToWait() {
        alarm.wakeAfter(NEVER.toNanos());
        alarm.wakeAfter(0);
        alarm.wakeAfter(-1);

        final var started = System.nanoTime();
        LockSupport.parkNanos(SHORT.toNanos());

        assertTrue(since(started).compareTo(SHORT) >= 0);
    }

    @Test
    void keepsWorkingWhenWokenAsItGoesOff() throws InterruptedException {
        // Another thread wakes this one up at random points around each time the alarm goes off, as
        // tasks do on a server. The alarm still has to work after all of that.
        final var sleeper = Thread.currentThread();
        final var done = new AtomicBoolean();
        final var waker = Thread.ofPlatform().start(() -> {
            while (!done.get()) {
                LockSupport.unpark(sleeper);
                LockSupport.parkNanos(50_000);
            }
        });

        for (var i = 0; i < 10_000; i++) {
            alarm.wakeAfter(50_000);
            LockSupport.park();
        }
        done.set(true);
        waker.join();

        // Lets the last alarm from the waits above go off first
        Thread.sleep(LONG);
        useUpWakeUp();

        wakesTheThreadThatSetIt();
    }

    private static Duration since(long started) {
        return Duration.ofNanos(System.nanoTime() - started);
    }
}
