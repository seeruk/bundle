package dev.seeruk.bundle.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.seeruk.bundle.core.storage.AtomicFiles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Saves each saved data file whole (see {@link AtomicFiles}), as Vanilla writes over the old file
 * in place, so a crash while saving can leave a file that can't be read, which Vanilla then treats
 * as having no data.
 */
@Mixin(SavedDataStorage.class)
abstract class SavedDataStorageMixin {
    @WrapOperation(
        method = "tryWrite",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/nbt/NbtIo;writeCompressed(Lnet/minecraft/nbt/CompoundTag;Ljava/nio/file/Path;)V"
        )
    )
    private void core$writeWhole(CompoundTag tag, Path file, Operation<Void> original) throws IOException {
        AtomicFiles.replace(file, temp -> original.call(tag, temp));
    }
}
