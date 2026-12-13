package dev.seeruk.bundle.metrics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class WorldFileMetricsTest {
    @TempDir
    private Path folder;

    @Test
    void sizeAddsUpFilesInEveryFolder() throws IOException {
        Files.write(folder.resolve("level.dat"), new byte[100]);
        Files.createDirectories(folder.resolve("dimensions/overworld/region"));
        Files.write(folder.resolve("dimensions/overworld/region/r.0.0.mca"), new byte[4096]);

        assertEquals(4196, WorldFileMetrics.size(folder));
    }

    @Test
    void sizeIsZeroIfTheresNoFolder() {
        assertEquals(0, WorldFileMetrics.size(folder.resolve("missing")));
    }
}
