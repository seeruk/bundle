package dev.seeruk.bundle.core.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Gives access to which saved data is loaded, and where each is saved, so whether some exists can
 * be checked without loading it, as Vanilla only checks by loading it. Also gives access to the
 * saves still being written, so a file can be deleted after them.
 */
@Mixin(SavedDataStorage.class)
public interface SavedDataStorageAccessor {
    @Accessor("cache")
    Map<SavedDataType<?>, Optional<SavedData>> getCache();

    @Accessor("dataFolder")
    Path getDataFolder();

    @Accessor("pendingWriteFuture")
    CompletableFuture<?> getPendingWriteFuture();

    @Invoker("getDataFile")
    Path invokeGetDataFile(Identifier id);
}
