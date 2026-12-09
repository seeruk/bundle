package dev.seeruk.bundle.leaders;

import dev.seeruk.bundle.core.api.StatEvents;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.stats.AllPlayerStats;
import dev.seeruk.bundle.core.tick.RetriedWork;
import dev.seeruk.bundle.leaders.command.LeadersCommand;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;

public class SeersLeaders implements ModInitializer {
    public static final String MOD_ID = "seers-leaders";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    // Halfway between Vanilla's autosaves, which are 5 minutes apart
    private static final int AUTOSAVE_OFFSET_TICKS = 150 * SharedConstants.TICKS_PER_SECOND;

    private static final RetriedWork PERIOD_CHECK = new RetriedWork(LOGGER, "The period check");
    private static final RetriedWork BOARD_REFRESH = new RetriedWork(LOGGER, "The board refresh");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, LeadersConfig.CODEC);
        final var clock = Clock.system(config.timezone());

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
            LeadersCommand.register(dispatcher, config));

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Leaders.forgetRemovedResults(server, config);
            Leaders.forgetRemovedRankings(server, config);
            Periods.forgetRemoved(server, config);
            Leaders.refresh(server, config);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> onEndServerTick(server, config, clock));
        // Also checked as a player joins, before their stats change, as nothing's checked while
        // Vanilla pauses an empty server, so a period only counts what happened before they joined
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
            PERIOD_CHECK.run(() -> Periods.endIfDue(server, config, clock), false));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Leaders.clear());
        StatEvents.STATS_RESETTING.register((server, resets) -> Periods.recordResets(server, resets, config::counts));

        LeaderMannequins.init();
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> LeaderMannequins.track(entity, config));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> LeaderMannequins.untrack(entity));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LeaderMannequins.clear());

        LOGGER.info("Initialized");
    }

    private static void warnAboutUnknownStats(MinecraftServer server, LeadersConfig config) {
        config.categories().forEach(category -> AllPlayerStats.unknownNames(server, category.stats()).forEach(name ->
            LOGGER.warn("Category '{}' uses '{}', which isn't a stat (yet), so it's counted as 0", category.id(), name)));
    }

    private static void onEndServerTick(MinecraftServer server, LeadersConfig config, Clock clock) {
        // On the first tick, rather than on start-up, as other mods make their objectives then
        if (server.getTickCount() == 1) {
            warnAboutUnknownStats(server, config);
        }
        // Periods are checked every second, so they end within a second of their schedule. They're
        // checked from ticks, rather than on start-up, so a period that ended while the server was
        // stopped only ends once every mod has started, and can listen for it.
        var refreshed = false;
        if (server.getTickCount() % SharedConstants.TICKS_PER_SECOND == 0) {
            refreshed = PERIOD_CHECK.run(() -> Periods.endIfDue(server, config, clock), false);
        }
        // Boards are refreshed less often, as reading every player's stats costs more. They're kept
        // off Vanilla's autosave ticks (every 5 minutes from start-up), so the two don't add up,
        // and aren't refreshed again if a period starting or ending just refreshed them.
        final var refreshTicks = config.refreshSeconds() * SharedConstants.TICKS_PER_SECOND;
        if (!refreshed && server.getTickCount() % refreshTicks == AUTOSAVE_OFFSET_TICKS % refreshTicks) {
            BOARD_REFRESH.run(() -> Leaders.refresh(server, config));
        }
    }
}
