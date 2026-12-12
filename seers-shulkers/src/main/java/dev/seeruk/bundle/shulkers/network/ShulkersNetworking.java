package dev.seeruk.bundle.shulkers.network;

import dev.seeruk.bundle.shulkers.BoxLocation;
import dev.seeruk.bundle.shulkers.ShulkersConfig;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;

/**
 * Network handling for the optional client part. Payloads are only sent to clients that support
 * them, so Vanilla clients aren't affected.
 */
public final class ShulkersNetworking {
    private ShulkersNetworking() {}

    public static void registerPayloads() {
        final var clientbound = PayloadTypeRegistry.clientboundPlay();
        clientbound.register(SettingsPayload.TYPE, SettingsPayload.CODEC);
        clientbound.register(OpenedBoxPayload.TYPE, OpenedBoxPayload.CODEC);
        clientbound.register(ShowInventoryPayload.TYPE, ShowInventoryPayload.CODEC);

        final var serverbound = PayloadTypeRegistry.serverboundPlay();
        serverbound.register(OpenBoxPayload.TYPE, OpenBoxPayload.CODEC);
        serverbound.register(GoBackPayload.TYPE, GoBackPayload.CODEC);
    }

    /**
     * Tells the player's client which features are turned on.
     */
    public static void sendSettings(ServerPlayer player, ShulkersConfig config) {
        send(player, SettingsPayload.of(config));
    }

    /**
     * Tells the player's client that the menu they have open is a shulker box that's an item.
     *
     * @param player   The player with the box open.
     * @param location Where the box is.
     */
    public static void sendOpenedBox(ServerPlayer player, BoxLocation location) {
        final var inventorySlot = Optional.of(location)
            .filter(box -> box.container() == player.getInventory())
            .map(BoxLocation::slot);
        send(player, new OpenedBoxPayload(player.containerMenu.containerId, inventorySlot));
    }

    /**
     * Tells the player's client to show their inventory, instead of the box they had open.
     */
    public static void showInventory(ServerPlayer player) {
        send(player, new ShowInventoryPayload());
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}
