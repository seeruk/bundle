package dev.seeruk.bundle.resourcezones.export;

import dev.seeruk.bundle.core.storage.ServerFiles;
import dev.seeruk.bundle.resourcezones.ResourceZones;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static dev.seeruk.bundle.resourcezones.SeersResourceZones.LOGGER;

/**
 * Writes each dimension's zone chunks to a file in the server's folder, as an MCA Selector
 * selection (see {@link ZoneCsv}).
 */
public final class ZoneExports {
    // Writes files on a thread of its own, so the server never waits for them, one at a time and in
    // the order they're asked for, so an older export never replaces a newer one
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().daemon().name("seers-resource-zones-export").factory()
    );

    private ZoneExports() {}

    /**
     * Writes every dimension's file, so each has one, even if it has no zones.
     */
    public static void exportAll(MinecraftServer server, String folder) {
        for (final var dimension : server.levelKeys()) {
            export(server, folder, dimension);
        }
    }

    /**
     * Writes the dimension's zone file to the folder, as its zones are now, on a background thread,
     * logging a warning if it can't. Files are written in the order they're asked for.
     *
     * @return When the file's been written, or failed to be.
     */
    public static CompletableFuture<Void> export(MinecraftServer server, String folder, ResourceKey<Level> dimension) {
        final var path = ZoneCsv.path(folder, dimension);
        final var chunks = ResourceZones.chunks(server, dimension);
        return CompletableFuture.runAsync(() -> write(server, path, dimension, chunks), WRITER);
    }

    private static void write(MinecraftServer server, String path, ResourceKey<Level> dimension, Set<ChunkPos> chunks) {
        try {
            ServerFiles.write(server, path, ZoneCsv.contents(chunks));
        } catch (IOException e) {
            LOGGER.warn("Couldn't export the resource zones in {} to {}", dimension.identifier(), path, e);
        }
    }
}
