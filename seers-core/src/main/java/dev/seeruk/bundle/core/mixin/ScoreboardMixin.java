package dev.seeruk.bundle.core.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.seeruk.bundle.core.api.StatEvents;
import dev.seeruk.bundle.core.stats.StatResets;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

/**
 * Fires {@link StatEvents#STATS_RESETTING} as a server's scoreboard scores are reset, i.e. go down
 * (see {@link StatResets}). Vanilla only says scores have been removed once they can't be read,
 * and doesn't say what a score was before it changed.
 */
@Mixin(Scoreboard.class)
abstract class ScoreboardMixin {
    @Inject(method = "removeObjective", at = @At("HEAD"))
    private void core$fireForObjective(Objective objective, CallbackInfo ci) {
        server().ifPresent(server -> StatResets.fireForObjective(server, objective));
    }

    @Inject(method = "resetSinglePlayerScore", at = @At("HEAD"))
    private void core$fireForScore(ScoreHolder holder, Objective objective, CallbackInfo ci) {
        server().ifPresent(server -> StatResets.fireForScore(server, holder, objective));
    }

    @Inject(method = "resetAllPlayerScores", at = @At("HEAD"))
    private void core$fireForHolder(ScoreHolder holder, CallbackInfo ci) {
        server().ifPresent(server -> StatResets.fireForHolder(server, holder));
    }

    @ModifyReturnValue(
        method = "getOrCreatePlayerScore(Lnet/minecraft/world/scores/ScoreHolder;Lnet/minecraft/world/scores/Objective;Z)Lnet/minecraft/world/scores/ScoreAccess;",
        at = @At("RETURN")
    )
    private ScoreAccess core$fireOnDrops(ScoreAccess score, ScoreHolder holder, Objective objective, boolean forceWritable) {
        // Not `server()`, as scores are changed often, so it's worth not making an `Optional`
        if ((Object) this instanceof ServerScoreboardAccessor scoreboard) {
            return StatResets.firingOnDrops(scoreboard.getServer(), holder, objective, score);
        }
        return score;
    }

    // The server, if this is a server's scoreboard, rather than a client's
    private Optional<MinecraftServer> server() {
        if ((Object) this instanceof ServerScoreboardAccessor scoreboard) {
            return Optional.of(scoreboard.getServer());
        }
        return Optional.empty();
    }
}
