package dev.seeruk.bundle.resourcezones.network;

import dev.seeruk.bundle.resourcezones.ResourceZones;
import dev.seeruk.bundle.resourcezones.ResourceZonesConfig;
import dev.seeruk.bundle.resourcezones.boundary.BoundarySegment;
import dev.seeruk.bundle.resourcezones.edit.ZoneEditor;
import dev.seeruk.bundle.resourcezones.particles.ZoneParticles;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Network handling for the optional client boundary renderer. Payloads are only sent to clients
 * that support them, so Vanilla clients keep using server-sent particles unchanged.
 */
public final class ResourceZonesNetworking {
    // Players whose client announced it renders zone boundaries itself
    private static final Set<UUID> CLIENT_RENDERERS = ConcurrentHashMap.newKeySet();

    private ResourceZonesNetworking() {}

    public static void registerPayloads() {
        final var clientbound = PayloadTypeRegistry.clientboundPlay();
        clientbound.register(ZonesPayload.TYPE, ZonesPayload.CODEC);
        clientbound.register(EditPreviewPayload.TYPE, EditPreviewPayload.CODEC);

        final var serverbound = PayloadTypeRegistry.serverboundPlay();
        serverbound.register(BoundaryClientPayload.TYPE, BoundaryClientPayload.CODEC);
    }

    /**
     * Notes whether the player's client renders boundaries itself.
     */
    public static void setClientRenderer(ServerPlayer player, boolean enabled) {
        if (enabled) {
            CLIENT_RENDERERS.add(player.getUUID());
        } else {
            CLIENT_RENDERERS.remove(player.getUUID());
        }
    }

    public static boolean hasClientRenderer(ServerPlayer player) {
        return CLIENT_RENDERERS.contains(player.getUUID());
    }

    public static void forget(ServerPlayer player) {
        CLIENT_RENDERERS.remove(player.getUUID());
    }

    public static void clear() {
        CLIENT_RENDERERS.clear();
    }

    /**
     * Sends the current dimension's zone walls and edit preview to the player, if their client
     * supports them.
     */
    public static void sendAll(ServerPlayer player, ResourceZonesConfig config) {
        sendZones(player, config.borders());
        sendEditPreview(player, config.edit().markers().colours());
    }

    /**
     * Sends the player's current dimension's zone walls and visibility setting.
     */
    public static void sendZones(ServerPlayer player, ResourceZonesConfig.Borders config) {
        if (!ServerPlayNetworking.canSend(player, ZonesPayload.TYPE)) {
            return;
        }

        final var level = player.level();
        final var segments = BoundarySegment.fromChunks(ResourceZones.chunks(level.getServer(), level.dimension()));
        sendZones(player, config, segments);
    }

    /**
     * Sends updated zone walls to every player in the dimension whose client supports them,
     * computing the merged segments once.
     */
    public static void sendZonesToDimension(
        MinecraftServer server,
        ResourceKey<Level> dimension,
        ResourceZonesConfig.Borders config
    ) {
        final var players = server.getPlayerList().getPlayers().stream()
            .filter(player -> player.level().dimension() == dimension)
            .filter(player -> ServerPlayNetworking.canSend(player, ZonesPayload.TYPE))
            .toList();
        if (players.isEmpty()) {
            return;
        }

        final var segments = BoundarySegment.fromChunks(ResourceZones.chunks(server, dimension));
        for (final var player : players) {
            sendZones(player, config, segments);
        }
    }

    /**
     * Sends the player's staged/pending edit preview walls in their current dimension.
     */
    public static void sendEditPreview(ServerPlayer player, ResourceZonesConfig.MarkerColours colours) {
        if (!ServerPlayNetworking.canSend(player, EditPreviewPayload.TYPE)) {
            return;
        }

        final var edit = ZoneEditor.edit(player);
        final var addedColour = colours.added().getValue();
        final var removedColour = colours.removed().getValue();
        if (edit.isEmpty()) {
            send(player, new EditPreviewPayload(false, addedColour, removedColour, List.of(), List.of()));
            return;
        }

        final var dimension = player.level().dimension();
        final var added = BoundarySegment.fromChunks(edit.get().added(dimension));
        final var removed = BoundarySegment.fromChunks(edit.get().removed(dimension));
        send(player, new EditPreviewPayload(true, addedColour, removedColour, added, removed));
    }

    private static void sendZones(
        ServerPlayer player,
        ResourceZonesConfig.Borders config,
        List<BoundarySegment> segments
    ) {
        final var visible = ZoneParticles.settings(player).visible();
        send(player, new ZonesPayload(visible, config.colour().getValue(), segments));
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}
