package dev.seeruk.bundle.core.tick;

import dev.seeruk.bundle.core.api.WorkEvents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.EventRecordingLogger;
import org.slf4j.event.Level;
import org.slf4j.event.SubstituteLoggingEvent;
import org.slf4j.helpers.SubstituteLogger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RetriedWorkTest {
    // Logs to a queue, and keeps each run the event's fired for, so both can be checked

    private static final List<WorkEvents.Run> RUNS = new ArrayList<>();

    private final Queue<SubstituteLoggingEvent> events = new ArrayDeque<>();
    private final RetriedWork work = new RetriedWork(
        new EventRecordingLogger(new SubstituteLogger("test", events, false), events),
        "test work"
    );

    @BeforeAll
    static void keepRuns() {
        WorkEvents.RAN.register(RUNS::add);
    }

    @BeforeEach
    void forgetRuns() {
        RUNS.clear();
    }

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

    @Test
    void firesTheEventWhetherOrNotTheWorkFails() {
        work.run(() -> 1, 0);
        work.run(RetriedWorkTest::fail, 0);

        assertEquals(List.of(false, true), RUNS.stream().map(WorkEvents.Run::failed).toList());
        assertEquals("test", RUNS.getFirst().mod());
        assertEquals("test work", RUNS.getFirst().name());
    }
}
