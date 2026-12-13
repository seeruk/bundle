package dev.seeruk.bundle.metrics;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class WorldSaveEventsGameTest {
    @GameTest
    public void firesOnceWhenTheWorldsSaved(GameTestHelper helper) {
        final var before = MetricsFixtures.saves();

        helper.getLevel().getServer().saveEverything(true, false, false);

        helper.assertValueEqual(MetricsFixtures.saves() - before, 1, "saves");
        helper.succeed();
    }
}
