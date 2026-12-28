package dev.seeruk.bundle.resourcezones.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.seeruk.bundle.resourcezones.client.ZoneBoundaryRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.WorldBorderRenderState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prepares, renders, and closes the resource zone boundary walls alongside Vanilla's
 * {@link WorldBorderRenderer}, supporting both OIT and classic transparency passes.
 */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Unique
    private final ZoneBoundaryRenderer seersResourceZones$boundaryRenderer = new ZoneBoundaryRenderer();

    @Inject(
        method = "prepareTranslucents",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;prepare(Lnet/minecraft/client/renderer/state/level/WorldBorderRenderState;Lnet/minecraft/world/phys/Vec3;DD)V"
        )
    )
    private void seersResourceZones$prepareBoundaries(CallbackInfo ci) {
        seersResourceZones$boundaryRenderer.prepare();
    }

    @WrapOperation(
        method = {"executeOit", "executeClassicTransparency"},
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;render(Lnet/minecraft/client/renderer/state/level/WorldBorderRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/world/phys/Vec3;DLnet/minecraft/client/renderer/oit/OitStage;)V"
        )
    )
    private void seersResourceZones$renderBoundaries(
        WorldBorderRenderer worldBorderRenderer,
        WorldBorderRenderState state,
        RenderPass renderPass,
        Vec3 cameraPos,
        double renderDistance,
        @Nullable OitStage oitStage,
        Operation<Void> original
    ) {
        original.call(worldBorderRenderer, state, renderPass, cameraPos, renderDistance, oitStage);
        seersResourceZones$boundaryRenderer.render(renderPass, cameraPos, oitStage);
    }

    @Inject(method = "close", at = @At("TAIL"))
    private void seersResourceZones$closeBoundaries(CallbackInfo ci) {
        seersResourceZones$boundaryRenderer.close();
    }
}
