package dev.seeruk.bundle.core.storage;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/**
 * Utilities for replacing files whole, so a crash part way through leaves either the old file or
 * the new one, never part of one. The crash can leave a {@code .tmp} file beside the file, which
 * nothing reads.
 */
public final class AtomicFiles {
    private AtomicFiles() {}

    /**
     * Writes a file's contents somewhere else in its folder, then moves them into its place. If the
     * writing fails, the file is left as it was. Its folder must already exist.
     *
     * @param file   The file to replace, or create if it isn't there.
     * @param writer Creates a file at the path it's given, with the new contents.
     * @throws IOException if the contents can't be written or moved into place
     */
    public static void replace(Path file, ContentsWriter writer) throws IOException {
        // Created by the writer, not `Files.createTempFile`, so it has the same permissions as any
        // other new file, rather than only its owner's. It ends in `.tmp`, not the file's own
        // extension, so nothing reading the folder takes it for a file of that kind.
        final var temp = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            writer.write(temp);
            move(temp, file);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // Moves the file atomically where the file system can, which most can within one folder
    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, ATOMIC_MOVE, REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, REPLACE_EXISTING);
        }
    }

    /**
     * Creates a file with its new contents.
     */
    @FunctionalInterface
    public interface ContentsWriter {
        void write(Path file) throws IOException;
    }
}
