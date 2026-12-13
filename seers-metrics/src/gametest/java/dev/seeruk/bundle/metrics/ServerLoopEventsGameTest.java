package dev.seeruk.bundle.metrics;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class ServerLoopEventsGameTest {
    @GameTest
    public void firesOnceAroundEachTick(GameTestHelper helper) {
        final var started = MetricsFixtures.loopsStarted();
        final var ended = MetricsFixtures.loopsEnded();

        // Tests run during a tick, so the loop they're in has always started, but not ended
        helper.assertValueEqual(started - ended, 1, "loops in progress");
        helper.runAfterDelay(
            5, () -> {
                helper.assertValueEqual(MetricsFixtures.loopsStarted() - started, 5, "loops started");
                helper.assertValueEqual(MetricsFixtures.loopsEnded() - ended, 5, "loops ended");
                helper.succeed();
            }
        );
    }
}
