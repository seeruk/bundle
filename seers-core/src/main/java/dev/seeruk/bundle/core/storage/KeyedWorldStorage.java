package dev.seeruk.bundle.core.storage;

import com.mojang.serialization.Codec;
import dev.seeruk.bundle.core.mixin.SavedDataStorageAccessor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static dev.seeruk.bundle.core.SeersCore.LOGGER;

/**
 * Server-wide data that's saved with the world, like {@link WorldStorage}, but with a value for
 * each key, each in its own file. A value is only loaded when it's first needed, then stays loaded
 * until the server stops, like Vanilla's saved data.
 *
 * <p>Any value should be immutable, and changed with {@link #set}, so it's always saved when it
 * changes.
 */
public final class KeyedWorldStorage<T> {
    // What Vanilla ends each saved data file's name with
    private static final String FILE_SUFFIX = ".dat";

    private final String modId;
    private final String folder;
    private final Codec<Holder<T>> codec;

    // Each key's type, made when it's first used. Concurrent, as keys can be used from any level's
    // thread.
    private final Map<String, SavedDataType<Holder<T>>> types = new ConcurrentHashMap<>();

    private KeyedWorldStorage(String modId, String folder, Codec<Holder<T>> codec) {
        this.modId = modId;
        this.folder = folder;
        this.codec = codec;
    }

    /**
     * @param modId  The mod the data belongs to.
     * @param folder What the data's called, which is also the folder its files are in.
     * @param codec  How to save and load each value.
     */
    public static <T> KeyedWorldStorage<T> create(String modId, String folder, Codec<T> codec) {
        return new KeyedWorldStorage<>(modId, folder, codec.xmap(Holder::new, Holder::value));
    }

    /**
     * The key's value, if one's been saved.
     *
     * @param server The server whose world the data is saved with.
     * @param key    The key, which is also its file's name, so it must only use lowercase letters,
     *               digits, {@code _}, {@code -}, and {@code .}.
     */
    public Optional<T> get(MinecraftServer server, String key) {
        return Optional.ofNullable(storage(server).get(type(key))).map(Holder::value);
    }

    /**
     * The key's value as it's saved in its file, ignoring any change since. Empty if there's no
     * file, or if it doesn't decode in full, which is logged as an error.
     *
     * @param server The server whose world the data is saved with.
     * @param key    The key, as in {@link #get}.
     */
    public Optional<T> readSaved(MinecraftServer server, String key) {
        return SavedDataFiles.read(server, type(key));
    }

    /**
     * Replaces the key's value, and marks it to be saved.
     *
     * @param server The server whose world the data is saved with.
     * @param key    The key, as in {@link #get}.
     * @param value  The key's new value.
     */
    public void set(MinecraftServer server, String key, T value) {
        final var holder = storage(server).computeIfAbsent(type(key));
        holder.value = value;
        holder.setDirty();
    }

    /**
     * Removes the key's value, and its file, so the key has no value. It waits for any save that's
     * still being written first, so that save can't bring the file back. If the file can't be
     * deleted, a warning is logged, and the value comes back the next time the server starts.
     *
     * @param server The server whose world the data is saved with.
     * @param key    The key, as in {@link #get}.
     */
    public void remove(MinecraftServer server, String key) {
        final var storage = (SavedDataStorageAccessor) storage(server);
        final var type = type(key);
        // Remembered as having nothing, as Vanilla does for data with no file
        storage.getCache().put(type, Optional.empty());
        // Waits for the save even if it fails, as only its timing matters here
        storage.getPendingWriteFuture().handle((result, error) -> null).join();
        final var file = storage.invokeGetDataFile(type.id());
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOGGER.warn("Couldn't delete {}, so it's been left behind", file, e);
        }
    }

    /**
     * Whether the key has a value, without loading it if it isn't loaded already.
     *
     * @param server The server whose world the data is saved with.
     * @param key    The key, as in {@link #get}.
     */
    public boolean exists(MinecraftServer server, String key) {
        final var storage = (SavedDataStorageAccessor) storage(server);
        final var type = type(key);
        final var loaded = storage.getCache().get(type);
        if (loaded != null) {
            return loaded.isPresent();
        }
        return Files.exists(storage.invokeGetDataFile(type.id()));
    }

    /**
     * The keys with a saved file, i.e. a regular file in the data's folder whose name ends as
     * Vanilla's saved data files do. A key whose value has only been set since the last save isn't
     * included.
     *
     * @param server The server whose world the data is saved with.
     * @throws IOException if the data's folder can't be read
     */
    public Set<String> savedKeys(MinecraftServer server) throws IOException {
        final var storage = (SavedDataStorageAccessor) storage(server);
        final var directory = Identifier.fromNamespaceAndPath(modId, folder).resolveAgainst(storage.getDataFolder());
        try (final var files = Files.list(directory)) {
            return files.filter(Files::isRegularFile)
                .map(file -> file.getFileName().toString())
                .filter(name -> name.endsWith(FILE_SUFFIX))
                .map(name -> name.substring(0, name.length() - FILE_SUFFIX.length()))
                .collect(Collectors.toUnmodifiableSet());
        } catch (NoSuchFileException e) {
            // Nothing's been saved yet
            return Set.of();
        }
    }

    private SavedDataType<Holder<T>> type(String key) {
        // No data fixer, as it's our own data, not Vanilla's
        return types.computeIfAbsent(key, ignored -> new SavedDataType<>(
            Identifier.fromNamespaceAndPath(modId, folder + "/" + key),
            () -> new Holder<>(null),
            codec,
            null
        ));
    }

    private static SavedDataStorage storage(MinecraftServer server) {
        return server.overworld().getDataStorage();
    }
}
