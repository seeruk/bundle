package dev.seeruk.bundle.core.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class AtomicFilesTest {
    @TempDir
    private Path folder;

    @Test
    void replacesTheFile() throws IOException {
        final var file = folder.resolve("data.dat");
        Files.writeString(file, "old");

        AtomicFiles.replace(file, temp -> Files.writeString(temp, "new"));

        assertEquals("new", Files.readString(file));
    }

    @Test
    void createsTheFileIfItIsNotThere() throws IOException {
        final var file = folder.resolve("data.dat");

        AtomicFiles.replace(file, temp -> Files.writeString(temp, "new"));

        assertEquals("new", Files.readString(file));
    }

    @Test
    void leavesNothingElseInTheFolder() throws IOException {
        final var file = folder.resolve("data.dat");

        AtomicFiles.replace(file, temp -> Files.writeString(temp, "new"));

        assertEquals(List.of(file), files());
    }

    @Test
    void givesTheFileTheSamePermissionsAsAnyNewFile() throws IOException {
        assumeTrue(folder.getFileSystem().supportedFileAttributeViews().contains("posix"));
        final var file = folder.resolve("data.dat");
        final var other = folder.resolve("other.dat");
        Files.writeString(other, "new");

        AtomicFiles.replace(file, temp -> Files.writeString(temp, "new"));

        assertEquals(Files.getPosixFilePermissions(other), Files.getPosixFilePermissions(file));
    }

    @Test
    void leavesTheFileAsItWasIfWritingFails() throws IOException {
        final var file = folder.resolve("data.dat");
        Files.writeString(file, "old");

        assertThrows(IOException.class, () -> AtomicFiles.replace(file, temp -> {
            Files.writeString(temp, "half wri");
            throw new IOException("Testing");
        }));

        assertEquals("old", Files.readString(file));
        assertEquals(List.of(file), files());
    }

    private List<Path> files() throws IOException {
        try (var files = Files.list(folder)) {
            return files.toList();
        }
    }
}
