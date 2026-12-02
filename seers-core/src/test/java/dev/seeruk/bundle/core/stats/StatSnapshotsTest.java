package dev.seeruk.bundle.core.stats;

import com.mojang.serialization.JsonOps;
import dev.seeruk.bundle.core.stats.StatSnapshots.Snapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class StatSnapshotsTest {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final Snapshot SNAPSHOT = new Snapshot(
        Instant.parse("2026-01-01T00:00:00Z"),
        Map.of(PLAYER, Map.of("jumps", 25, "mined", 3))
    );

    @Test
    void decodesWholeSnapshots() {
        final var encoded = Snapshot.CODEC.encodeStart(JsonOps.INSTANCE, SNAPSHOT).getOrThrow();

        assertEquals(SNAPSHOT, Snapshot.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    @Test
    void givesNothingForASnapshotWithAnyStatThatDoesntDecode() {
        final var encoded = Snapshot.CODEC.encodeStart(JsonOps.INSTANCE, SNAPSHOT).getOrThrow().getAsJsonObject();
        encoded.getAsJsonObject("values").getAsJsonObject(PLAYER.toString()).addProperty("mined", "lots");

        final var decoded = Snapshot.CODEC.parse(JsonOps.INSTANCE, encoded).resultOrPartial(error -> {});

        assertEquals(Optional.empty(), decoded);
    }
}
