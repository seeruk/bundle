package dev.seeruk.bundle.core.mixin;

import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Makes the loaded saved data a concurrent map, as Vanilla's is a plain one, so loading saved data
 * from more than one level's thread at once can't corrupt it. Vanilla still checks for loaded data
 * and loads it in separate steps, so two threads loading the same data at once can each load their
 * own copy, and only one copy is kept.
 */
@Mixin(SavedDataStorage.class)
abstract class SavedDataStorageCacheMixin {
    @Shadow
    @Final
    @Mutable
    private Map<SavedDataType<?>, Optional<SavedData>> cache;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void core$makeCacheConcurrent(CallbackInfo ci) {
        cache = new ConcurrentHashMap<>();
    }
}
