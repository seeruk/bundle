package dev.seeruk.bundle.propswap;

import dev.seeruk.bundle.core.actionbar.ActionBarMessages;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.propswap.api.PropSwapEvents;
import dev.seeruk.bundle.propswap.command.PropSwapCommand;
import dev.seeruk.bundle.propswap.lock.LockedBlocks;
import dev.seeruk.bundle.propswap.network.PropSwapNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SeersPropSwap implements ModInitializer {
    public static final String MOD_ID = "seers-propswap";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /**
     * Runs after the default phase, so claim mods (etc.) can deny an interaction first.
     */
    public static final Identifier LATE_PHASE = id("late");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, PropSwapConfig.CODEC);

        LockedBlocks.init();
        PropSwapNetworking.registerPayloads();

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
            PropSwapCommand.register(dispatcher, config.messages()));

        UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE_PHASE);
        UseBlockCallback.EVENT.register(LATE_PHASE, (player, level, hand, hit) ->
            PropSwapInteraction.swap(player, level, hand, hit, config.messages()));

        ServerPlayConnectionEvents.DISCONNECT.register((listener, server) -> PropSwapMode.forget(listener.getPlayer()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PropSwapMode.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> onEndServerTick(server, config));

        ActionBarMessages.register(id("reminder"), player -> PropSwapReminder.message(player, config.messages()));

        ServerLifecycleEvents.SERVER_STARTED.register(PropSwapStats::ensureObjectives);
        PropSwapEvents.SWAPPED.register(PropSwapStats::recordSwapped);

        LOGGER.info("Initialized");
    }

    private static void onEndServerTick(MinecraftServer server, PropSwapConfig config) {
        LockedBlocks.forgetRecentlyUnlocked();
        PropSwapMode.expireIdle(server, config.messages());
    }
}
