package dev.seeruk.bundle.resourcezones.client;

import dev.seeruk.bundle.resourcezones.network.BoundaryClientPayload;
import dev.seeruk.bundle.resourcezones.network.EditPreviewPayload;
import dev.seeruk.bundle.resourcezones.network.ZonesPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import static dev.seeruk.bundle.resourcezones.SeersResourceZones.LOGGER;

/**
 * The optional client part of Resource Zones. Renders resource zones and uncommitted edit previews
 * as world-border-style walls instead of relying on particles, so they can be seen from much
 * further away without hitting the particle cap.
 *
 * <p>It only does anything when connected to a server with Resource Zones installed.
 */
public class SeersResourceZonesClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ZonesPayload.TYPE, (payload, context) ->
            ZoneBoundaryState.updateZones(payload));
        ClientPlayNetworking.registerGlobalReceiver(EditPreviewPayload.TYPE, (payload, context) ->
            ZoneBoundaryState.updateEditPreview(payload));

        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
            ZoneBoundaryState.reset();
            if (ClientPlayNetworking.canSend(BoundaryClientPayload.TYPE)) {
                ClientPlayNetworking.send(new BoundaryClientPayload(true));
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> ZoneBoundaryState.reset());

        LOGGER.info("Initialized client");
    }
}
