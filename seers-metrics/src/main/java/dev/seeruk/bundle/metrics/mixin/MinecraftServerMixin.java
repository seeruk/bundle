package dev.seeruk.bundle.metrics.mixin;

import dev.seeruk.bundle.metrics.ServerLoopEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires {@link ServerLoopEvents} each time the server goes round its main loop.
 */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
    @Shadow
    private long nextTickTimeNanos;

    @Unique
    private long metrics$lateNanos;

    // Before Vanilla moves `nextTickTimeNanos` on, as that skips any ticks it's too far behind to
    // catch up on, which would hide how late this one is
    @Inject(
        method = "runServer",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/ServerTickRateManager;nanosecondsPerTick()J")
    )
    private void metrics$measureLateness(CallbackInfo ci) {
        metrics$lateNanos = Math.max(0, Util.getNanos() - nextTickTimeNanos);
    }

    @Inject(method = "processPacketsAndTick", at = @At("HEAD"))
    private void metrics$startLoop(boolean sprinting, CallbackInfo ci) {
        final var lateNanos = sprinting ? 0 : metrics$lateNanos;
        ServerLoopEvents.START.invoker().onStart((MinecraftServer) (Object) this, lateNanos);
    }

    @Inject(method = "processPacketsAndTick", at = @At("TAIL"))
    private void metrics$endLoop(boolean sprinting, CallbackInfo ci) {
        ServerLoopEvents.END.invoker().onEnd((MinecraftServer) (Object) this);
    }
}
