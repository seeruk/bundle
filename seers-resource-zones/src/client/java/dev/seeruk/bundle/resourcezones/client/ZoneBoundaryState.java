package dev.seeruk.bundle.resourcezones.client;

import dev.seeruk.bundle.resourcezones.boundary.BoundarySegment;
import dev.seeruk.bundle.resourcezones.network.EditPreviewPayload;
import dev.seeruk.bundle.resourcezones.network.ZonesPayload;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Holds the latest resource zone and edit preview boundaries sent by the server.
 */
final class ZoneBoundaryState {
    private static final AtomicInteger VERSION = new AtomicInteger();
    private static final AtomicReference<Snapshot> CURRENT = new AtomicReference<>(Snapshot.EMPTY);

    private ZoneBoundaryState() {}

    static Snapshot current() {
        return CURRENT.get();
    }

    static void updateZones(ZonesPayload payload) {
        CURRENT.updateAndGet(current -> new Snapshot(
            payload.visible(),
            payload.colour(),
            payload.segments(),
            current.editing(),
            current.addedColour(),
            current.removedColour(),
            current.addedSegments(),
            current.removedSegments(),
            VERSION.incrementAndGet()
        ));
    }

    static void updateEditPreview(EditPreviewPayload payload) {
        CURRENT.updateAndGet(current -> new Snapshot(
            current.visible(),
            current.zoneColour(),
            current.zoneSegments(),
            payload.editing(),
            payload.addedColour(),
            payload.removedColour(),
            payload.added(),
            payload.removed(),
            VERSION.incrementAndGet()
        ));
    }

    static void reset() {
        CURRENT.set(new Snapshot(
            false,
            0,
            List.of(),
            false,
            0,
            0,
            List.of(),
            List.of(),
            VERSION.incrementAndGet()
        ));
    }

    record Snapshot(
        boolean visible,
        int zoneColour,
        List<BoundarySegment> zoneSegments,
        boolean editing,
        int addedColour,
        int removedColour,
        List<BoundarySegment> addedSegments,
        List<BoundarySegment> removedSegments,
        int version
    ) {
        static final Snapshot EMPTY = new Snapshot(false, 0, List.of(), false, 0, 0, List.of(), List.of(), 0);

        boolean showZones() {
            return (visible || editing) && !zoneSegments.isEmpty();
        }

        boolean showAdded() {
            return editing && !addedSegments.isEmpty();
        }

        boolean showRemoved() {
            return editing && !removedSegments.isEmpty();
        }
    }
}
