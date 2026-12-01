package dev.seeruk.bundle.resourcezones.reset;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZoneResetDataTest {
    private static final ChunkPos FIRST = new ChunkPos(1, -2);
    private static final ChunkPos SECOND = new ChunkPos(-3, 4);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void onlyNewChunksMarkTheDataDirty() {
        final var data = ZoneResetData.TYPE.constructor().get();
        data.rememberGenerated(Level.OVERWORLD, FIRST);
        assertTrue(data.isDirty());

        data.setDirty(false); // The save has collected the data.
        data.rememberGenerated(Level.OVERWORLD, FIRST);
        assertFalse(data.isDirty());

        data.rememberGenerated(Level.OVERWORLD, SECOND);
        assertTrue(data.isDirty());
    }

    @Test
    void snapshotsDontChangeWhenNewChunksAreRemembered() {
        final var data = ZoneResetData.TYPE.constructor().get();
        data.rememberGenerated(Level.OVERWORLD, FIRST);
        final var snapshot = data.snapshot();

        data.rememberGenerated(Level.OVERWORLD, SECOND);
        assertEquals(Set.of(FIRST), snapshot.generated().in(Level.OVERWORLD));
        assertEquals(Set.of(FIRST, SECOND), data.snapshot().generated().in(Level.OVERWORLD));
    }

    @Test
    void preservesTheSavedFormatAndReloadsNewlyTrackedChunks(@TempDir Path folder) throws IOException {
        final var file = folder.resolve("seers-resource-zones/zone_resets.dat");
        final var initial = ResetHistory.EMPTY
            .withReset(Map.of(Level.NETHER, Set.of(FIRST)))
            .withGenerated(Level.OVERWORLD, FIRST);
        final var tag = new CompoundTag();
        tag.put("data", ResetHistory.CODEC.encodeStart(NbtOps.INSTANCE, initial).getOrThrow());
        NbtUtils.addCurrentDataVersion(tag);
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(tag, file);

        try (final var storage = new SavedDataStorage(folder, DataFixers.getDataFixer(), RegistryAccess.EMPTY)) {
            final var data = storage.computeIfAbsent(ZoneResetData.TYPE);
            assertEquals(initial, data.snapshot());
            data.rememberGenerated(Level.OVERWORLD, SECOND);
        }

        final var expected = initial.withGenerated(Level.OVERWORLD, SECOND);
        final var saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        assertEquals(expected, ResetHistory.CODEC.parse(NbtOps.INSTANCE, saved.get("data")).getOrThrow());
        try (final var storage = new SavedDataStorage(folder, DataFixers.getDataFixer(), RegistryAccess.EMPTY)) {
            assertEquals(expected, storage.computeIfAbsent(ZoneResetData.TYPE).snapshot());
        }
    }
}
