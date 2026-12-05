package dev.seeruk.bundle.nicks;

import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.core.names.PlayerNames;
import dev.seeruk.bundle.core.tablist.TabList;
import dev.seeruk.bundle.nicks.api.NicksEvents;
import dev.seeruk.bundle.nicks.command.NickCommand;
import dev.seeruk.bundle.text.TextTemplate;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SeersNicks implements ModInitializer {
    public static final String MOD_ID = "seers-nicks";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        final var config = ModConfig.load(MOD_ID, NicksConfig.CODEC);

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) ->
            NickCommand.register(dispatcher, config.messages()));

        ServerLifecycleEvents.SERVER_STARTED.register(Nicknames::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Nicknames.clear());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
            releaseUsername(server, handler.player, config.messages().released()));

        TabList.NAME.register(TabList.REPLACE, (player, name) -> NicksTabList.name(player, name, config.tabListName()));
        PlayerNames.NAME.register((server, id) -> Nicknames.displayName(id));

        ServerLifecycleEvents.SERVER_STARTED.register(NicksStats::ensureObjectives);
        NicksEvents.CHANGED.register(NicksStats::recordNickChanged);

        LOGGER.info("Initialized");
    }

    private static void releaseUsername(MinecraftServer server, ServerPlayer joined, TextTemplate released) {
        Nicknames.releaseUsername(server, new NameAndId(joined.getUUID(), joined.getGameProfile().name()), released);
    }
}
