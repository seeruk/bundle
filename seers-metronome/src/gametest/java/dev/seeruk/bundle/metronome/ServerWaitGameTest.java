package dev.seeruk.bundle.metronome;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Util;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class ServerWaitGameTest {
    // GameTest servers don't wait between ticks, so these only cover waiting for something else

    @GameTest
    public void hasAnAlarmOnlyOnMacOs(GameTestHelper helper) {
        final var isMacOs = Util.getPlatform() == Util.OS.OSX;
        helper.assertValueEqual(SeersMetronome.alarm().isPresent(), isMacOs, "has an alarm");
        helper.succeed();
    }

    @GameTest
    public void runsTasksFromOtherThreadsWhileWaiting(GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var delayed = CompletableFuture.delayedExecutor(20, TimeUnit.MILLISECONDS);
        final var ranOn = CompletableFuture.runAsync(() -> {}, delayed).thenApplyAsync(_ -> Thread.currentThread(), server);

        server.managedBlock(ranOn::isDone);

        helper.assertValueEqual(ranOn.join(), server.getRunningThread(), "thread");
        helper.succeed();
    }
}
