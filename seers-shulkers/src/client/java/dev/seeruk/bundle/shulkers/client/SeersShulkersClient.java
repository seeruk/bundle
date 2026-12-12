package dev.seeruk.bundle.shulkers.client;

import dev.seeruk.bundle.shulkers.ShulkerDyeing;
import dev.seeruk.bundle.shulkers.network.OpenedBoxPayload;
import dev.seeruk.bundle.shulkers.network.SettingsPayload;
import dev.seeruk.bundle.shulkers.network.ShowInventoryPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import static dev.seeruk.bundle.shulkers.SeersShulkers.LOGGER;

/**
 * The optional client part of Shulkers. It lets players go back from a shulker box that's open as
 * an item, and open them from the creative mode inventory. It also stops the client from showing
 * what Vanilla would do when a player opens a box or dyes a shulker.
 *
 * <p>It only does anything when the server says so, so nothing changes on servers without Shulkers.
 */
public class SeersShulkersClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (payload, context) ->
            ServerSettings.set(payload));
        ClientPlayNetworking.registerGlobalReceiver(OpenedBoxPayload.TYPE, (payload, context) ->
            OpenedBoxScreen.rememberBox(context.player(), payload));
        ClientPlayNetworking.registerGlobalReceiver(ShowInventoryPayload.TYPE, (payload, context) ->
            OpenedBoxScreen.showInventory(context.client()));

        // Everything's always off on a new connection, until the server says otherwise
        ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> forgetServer());
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> forgetServer());

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> listenToBoxScreen(screen));

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
            leaveDyeingToServer(player, level, hand, entity));

        LOGGER.info("Initialized client");
    }

    private static void forgetServer() {
        ServerSettings.reset();
        OpenedBoxScreen.forgetBox();
    }

    private static void listenToBoxScreen(Screen screen) {
        if (screen instanceof ShulkerBoxScreen) {
            ScreenKeyboardEvents.allowKeyPress(screen).register(OpenedBoxScreen::goBackIfEscape);
        }
    }

    // Returning `CONSUME` sends the click to the server without the client going on to use the off
    // hand too. The server swings the player's arm, so the client doesn't.
    private static InteractionResult leaveDyeingToServer(
        Player player,
        Level level,
        InteractionHand hand,
        Entity entity
    ) {
        if (!level.isClientSide() || !ServerSettings.dyeing() || player.isSpectator()) {
            return InteractionResult.PASS;
        }

        if (!(entity instanceof Shulker) || !entity.isAlive() || !ShulkerDyeing.isDye(player.getItemInHand(hand))) {
            return InteractionResult.PASS;
        }
        return InteractionResult.CONSUME;
    }
}
