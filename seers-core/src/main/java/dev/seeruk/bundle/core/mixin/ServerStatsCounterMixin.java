package dev.seeruk.bundle.core.mixin;

import dev.seeruk.bundle.core.api.StatEvents;
import dev.seeruk.bundle.core.stats.StatResets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires {@link StatEvents#STATS_RESETTING} as players' Vanilla stats are set lower (see
 * {@link StatResets}), as Vanilla doesn't say what a stat was before it changed.
 */
@Mixin(ServerStatsCounter.class)
abstract class ServerStatsCounterMixin {
    @Inject(method = "setValue", at = @At("HEAD"))
    private void core$fireIfLower(Player player, Stat<?> stat, int count, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer) {
            StatResets.fireForStatIfLower(serverPlayer, stat, ((StatsCounter) (Object) this).getValue(stat), count);
        }
    }
}
