package dev.seeruk.bundle.core.tick;

import org.junit.jupiter.api.Test;
import org.slf4j.event.EventRecordingLogger;
import org.slf4j.event.Level;
import org.slf4j.event.SubstituteLoggingEvent;
import org.slf4j.helpers.SubstituteLogger;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RetriedWorkTest {
    // Logs to a queue, so what's logged can be checked

    private final Queue<SubstituteLoggingEvent> events = new ArrayDeque<>();
    private final RetriedWork work = new RetriedWork(
        new EventRecordingLogger(new SubstituteLogger("test", events, false), events),
        "The test work"
    );

    private List<Level> logged() {
        return events.stream().map(SubstituteLoggingEvent::getLevel).toList();
    }

    private static int fail() {
        throw new IllegalStateException("Failed on purpose");
    }

    @Test
    void returnsWhatTheWorkReturnsWithoutLogging() {
        assertEquals(1, work.run(() -> 1, 0));
        assertEquals(List.of(), logged());
    }

    @Test
    void returnsTheFallbackWhenTheWorkFails() {
        assertEquals(0, work.run(RetriedWorkTest::fail, 0));
    }

    @Test
    void logsOnlyTheFirstFailureWithItsException() {
        work.run(RetriedWorkTest::fail, 0);
        work.run(RetriedWorkTest::fail, 0);
        work.run(RetriedWorkTest::fail, 0);

        assertEquals(List.of(Level.ERROR), logged());
        assertEquals(IllegalStateException.class, events.peek().getThrowable().getClass());
    }

    @Test
    void logsTheWorkSucceedingOnlyOnceAfterFailing() {
        work.run(RetriedWorkTest::fail, 0);
        work.run(() -> 1, 0);
        work.run(() -> 1, 0);

        assertEquals(List.of(Level.ERROR, Level.INFO), logged());
    }

    @Test
    void logsAFailureAgainOnceTheWorkHasSucceeded() {
        work.run(RetriedWorkTest::fail, 0);
        work.run(() -> 1, 0);
        work.run(RetriedWorkTest::fail, 0);

        assertEquals(List.of(Level.ERROR, Level.INFO, Level.ERROR), logged());
    }
}
