package dev.seeruk.bundle.resourcezones;

import dev.seeruk.bundle.core.actionbar.ActionBarMessages;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.resourcezones.api.ResourceZoneEvents;
import dev.seeruk.bundle.resourcezones.command.ResourceZonesCommand;
import dev.seeruk.bundle.resourcezones.edit.ZoneEditStatus;
import dev.seeruk.bundle.resourcezones.edit.ZoneEditor;
import dev.seeruk.bundle.resourcezones.export.ZoneExports;
import dev.seeruk.bundle.resourcezones.network.BoundaryClientPayload;
import dev.seeruk.bundle.resourcezones.network.ResourceZonesNetworking;
import dev.seeruk.bundle.resourcezones.particles.EditMarkers;
import dev.seeruk.bundle.resourcezones.particles.ZoneParticles;
import dev.seeruk.bundle.resourcezones.reset.ZoneResets;
import dev.seeruk.bundle.resourcezones.scry.ScryZones;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

public class SeersResourceZones implements ModInitializer {
    public static final String MOD_ID = "seers-resource-zones";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, ResourceZonesConfig.CODEC);
        ResourceZonesNetworking.registerPayloads();

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
            ResourceZonesCommand.register(dispatcher, config.messages()));

        final var borders = config.borders();
        final var markerColours = config.edit().markers().colours();
        ServerTickEvents.END_SERVER_TICK.register(server -> ZoneParticles.showAll(server, borders));

        // Optional client boundary renderer sync (initial state is sent once the client announces itself)
        ServerPlayNetworking.registerGlobalReceiver(BoundaryClientPayload.TYPE, (payload, context) -> {
            final var player = context.player();
            ResourceZonesNetworking.setClientRenderer(player, payload.enabled());
            ResourceZonesNetworking.sendAll(player, config);
        });
        ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) ->
            ResourceZonesNetworking.sendAll(player, config));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
            ResourceZonesNetworking.sendAll(newPlayer, config));
        ResourceZoneEvents.CHANGED.register((server, dimension) ->
            ResourceZonesNetworking.sendZonesToDimension(server, dimension, borders));
        ZoneEditor.setChangeListener(player -> ResourceZonesNetworking.sendEditPreview(player, markerColours));
        ZoneParticles.setSettingsListener(player -> ResourceZonesNetworking.sendZones(player, borders));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            ResourceZonesNetworking.forget(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ResourceZonesNetworking.clear());

        final var notice = config.notice().format(Map.of());
        ActionBarMessages.register(id("notice"), player -> ZoneNotice.message(player, notice));

        // Editing zones
        final var edit = config.edit();
        ServerTickEvents.END_SERVER_TICK.register(ZoneEditor::markAll);
        ServerTickEvents.END_SERVER_TICK.register(server -> EditMarkers.showAll(server, edit.markers()));
        ActionBarMessages.register(id("edit_status"), player -> ZoneEditStatus.message(player, edit.status()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ZoneEditor.forget(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ZoneEditor.clear());

        // Exporting zones (automatically)
        final var exportFolder = config.export().folder();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> ZoneExports.exportAll(server, exportFolder));
        ResourceZoneEvents.CHANGED.register((server, dimension) -> ZoneExports.export(server, exportFolder, dimension));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ZoneExports.finishPending());

        // Zone resets, found as levels load, before chunks are, and recorded on server started
        final var reset = config.reset();
        ServerLevelEvents.LOAD.register(ZoneResets::findResets);
        ServerLifecycleEvents.SERVER_STARTED.register(SeersResourceZones::updateResetHistory);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ZoneResets.clear());
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> ZoneResets.rememberGenerated(level, chunk));
        ResourceZoneEvents.CHANGED.register(ZoneResets::refreshGenerated);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
            moveIfChunkResetSinceLastJoin(handler.player, reset));

        // Who's in a zone, before stats count their time there
        ServerTickEvents.END_SERVER_TICK.register(ZonePresence::updateAll);
        ResourceZoneEvents.CHANGED.register(ZonePresence::recheckQuietly);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ZonePresence.forget(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ZonePresence.clear());

        // Showing zones on Scry's maps, if it's installed
        if (FabricLoader.getInstance().isModLoaded("scry-api")) {
            final var scry = config.scry();
            ServerLifecycleEvents.SERVER_STARTED.register(server -> ScryZones.setLayer(server, scry));
            ResourceZoneEvents.CHANGED.register((server, dimension) -> ScryZones.setLayer(server, scry));
        }

        ServerLifecycleEvents.SERVER_STARTED.register(ResourceZonesStats::ensureObjectives);
        ServerTickEvents.END_SERVER_TICK.register(ResourceZonesStats::recordZoneTick);
        ResourceZoneEvents.PLAYER_ENTERED.register(ResourceZonesStats::recordZoneEntered);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) ->
            ResourceZonesStats.recordBlockMined(level, player, pos));

        LOGGER.info("Initialized");
    }

    /**
     * Records the resets found as levels loaded, then remembers the zone chunks that exist now as
     * generated, so they're only counted as reset if they're deleted after this.
     */
    private static void updateResetHistory(MinecraftServer server) {
        ZoneResets.recordFoundResets(server);
        server.levelKeys().forEach(dimension -> ZoneResets.refreshGenerated(server, dimension));
    }

    /**
     * Moves the player out of their chunk if it was reset since they were last here, then notes
     * they've seen every reset so far.
     */
    private static void moveIfChunkResetSinceLastJoin(ServerPlayer player, ResourceZonesConfig.Reset config) {
        ZoneResets.moveIfChunkReset(player, config);
        ZoneResets.markResetsSeen(player);
    }
}
