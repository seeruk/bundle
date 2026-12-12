package dev.seeruk.bundle.metronome.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.seeruk.bundle.metronome.SeersMetronome;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sets an alarm before the server waits (e.g. for its next tick), so the wait ends on time.
 */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
    @WrapOperation(
        method = "waitForTasks",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/concurrent/locks/LockSupport;parkNanos(Ljava/lang/Object;J)V"
        )
    )
    private void metronome$setAlarm(Object blocker, long nanos, Operation<Void> park) {
        SeersMetronome.alarm().ifPresent(alarm -> alarm.wakeAfter(nanos));
        park.call(blocker, nanos);
    }
}
