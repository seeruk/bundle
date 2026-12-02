package dev.seeruk.bundle.core.storage;

import dev.seeruk.bundle.core.mixin.SavedDataStorageAccessor;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.Optional;

import static dev.seeruk.bundle.core.SeersCore.LOGGER;

final class SavedDataFiles {
    private SavedDataFiles() {}

    // Reads the type's file from disk. Unlike Vanilla, which keeps whatever part of a file decodes,
    // this gives nothing unless all of it does.
    static <T> Optional<T> read(MinecraftServer server, SavedDataType<Holder<T>> type) {
        final var level = server.overworld();
        final var storage = level.getDataStorage();
        final var file = ((SavedDataStorageAccessor) storage).invokeGetDataFile(type.id());
        try {
            final var version = SharedConstants.getCurrentVersion().dataVersion().version();
            final var tag = storage.readTagFromDisk(file, type.dataFixType(), version);
            final var data = tag.get("data");
            if (data == null) {
                throw new IOException("Missing saved data tag");
            }

            final var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            return Optional.of(type.codec().parse(ops, data).getOrThrow(IOException::new).value());
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Couldn't fully read saved data from {}", file, e);
            return Optional.empty();
        }
    }
}
