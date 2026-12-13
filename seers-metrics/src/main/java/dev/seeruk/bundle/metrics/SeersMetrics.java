package dev.seeruk.bundle.metrics;

import dev.seeruk.bundle.core.api.WorkEvents;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.tick.RetriedWork;
import dev.seeruk.bundle.discord.api.DiscordStatus;
import io.prometheus.metrics.instrumentation.jvm.JvmMetrics;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

public class SeersMetrics implements ModInitializer {
    public static final String MOD_ID = "seers-metrics";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final RetriedWork SNAPSHOT = new RetriedWork(LOGGER, "snapshot");

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, MetricsConfig.CODEC);
        // Not the library's shared registry, so other mods' metrics can't clash with these
        final var registry = new PrometheusRegistry();

        final var ticks = new TickMetrics(registry, System::nanoTime);
        ServerLoopEvents.START.register((server, lateNanos) -> ticks.recordStart(server.getTickCount(), lateNanos));
        ServerLoopEvents.END.register(server -> ticks.recordEnd(server.getTickCount()));

        final var players = new PlayerMetrics(registry);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> players.recordJoin());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> players.recordLeave());

        final var levels = new LevelMetrics(registry);
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> levels.recordChunkLoad(level, generated));

        final var saves = new SaveMetrics(registry);
        WorldSaveEvents.SAVED.register((server, took) -> saves.record(took));

        final var work = new WorkMetrics(registry);
        WorkEvents.RAN.register(work::record);

        if (FabricLoader.getInstance().isModLoaded("seers-discord")) {
            DiscordMetrics.register(registry, DiscordStatus::current);
        }

        final var afk = afkMetrics(registry);
        ServerTickEvents.END_SERVER_TICK.register(server -> onEndServerTick(server, players, levels, afk));

        JvmMetrics.builder().register(registry);
        SystemMetrics.register(registry);
        AllocationMetrics.register(registry);
        new GcMetrics(registry).start();

        final var endpoint = new MetricsEndpoint(registry);
        ServerLifecycleEvents.SERVER_STARTED.register(server -> startIfDedicated(server, config, registry, endpoint));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> endpoint.stop());

        LOGGER.info("Initialized");
    }

    private static Optional<AfkMetrics> afkMetrics(PrometheusRegistry registry) {
        if (!FabricLoader.getInstance().isModLoaded("seers-afk")) {
            return Optional.empty();
        }
        return Optional.of(new AfkMetrics(registry));
    }

    private static void onEndServerTick(
        MinecraftServer server,
        PlayerMetrics players,
        LevelMetrics levels,
        Optional<AfkMetrics> afk
    ) {
        if (server.getTickCount() % SharedConstants.TICKS_PER_SECOND == 0) {
            SNAPSHOT.run(() -> {
                players.recordPings(server);
                levels.update(server);
                afk.ifPresent(metrics -> metrics.update(server));
            });
        }
    }

    // Starts everything that's only for dedicated servers. A singleplayer world can be closed and
    // another opened, and its metrics aren't worth handling that for.
    private static void startIfDedicated(
        MinecraftServer server,
        MetricsConfig config,
        PrometheusRegistry registry,
        MetricsEndpoint endpoint
    ) {
        if (!server.isDedicatedServer()) {
            LOGGER.info("Not serving metrics, as they're only for dedicated servers");
            return;
        }

        WorldFileMetrics.start(registry, server.getWorldPath(LevelResource.ROOT));
        endpoint.start(config);
    }
}
