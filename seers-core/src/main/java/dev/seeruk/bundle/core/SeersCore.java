package dev.seeruk.bundle.core;

import dev.seeruk.bundle.core.actionbar.ActionBarMessages;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.stats.StatSnapshots;
import dev.seeruk.bundle.core.tick.TickStats;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SeersCore implements ModInitializer {
    public static final String MOD_ID = "seers-core";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> TickStats.reset());
        // In a phase before every other mod's, so nothing's held or released a snapshot yet
        final var snapshots = id("stat_snapshots");
        ServerLifecycleEvents.SERVER_STARTED.addPhaseOrdering(snapshots, Event.DEFAULT_PHASE);
        ServerLifecycleEvents.SERVER_STARTED.register(snapshots, StatSnapshots::deleteUnheld);

        // Timed in a phase before and after every other mod's, so all of their tick work counts
        final var timing = id("tick_stats");
        ServerTickEvents.START_SERVER_TICK.addPhaseOrdering(timing, Event.DEFAULT_PHASE);
        ServerTickEvents.START_SERVER_TICK.register(timing, server -> TickStats.recordTickStart(System.nanoTime()));
        ServerTickEvents.END_SERVER_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, timing);
        ServerTickEvents.END_SERVER_TICK.register(timing, server -> TickStats.recordTickEnd(System.nanoTime()));

        ServerTickEvents.END_SERVER_TICK.register(ActionBarMessages::updateAll);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ActionBarMessages.forget(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ActionBarMessages.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> AllPlayerStats.clear());

        LOGGER.info("Initialized");
    }
}
