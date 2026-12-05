package dev.seeruk.bundle.nicks;

import dev.seeruk.bundle.core.tablist.TabList;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;

import java.util.Map;
import java.util.UUID;

/**
 * Shows nicknames in the tab list, through core's {@link TabList}.
 */
public final class NicksTabList {
    private NicksTabList() {}

    /**
     * Returns a nicknamed player's tab list name with their nickname and username, or {@code name}
     * if they don't have a nickname.
     *
     * @param player   The player whose tab list name it is.
     * @param name     Their tab list name so far.
     * @param template How nicknamed players are shown, using {@code ${nickname}} for their nickname
     *                 (with their team's styling) and {@code ${username}} for their username.
     */
    public static Component name(ServerPlayer player, Component name, TextTemplate template) {
        return Nicknames.displayName(player.getUUID())
            .map(nickname -> template.format(Map.of(
                "nickname", PlayerTeam.formatNameForTeam(player.getTeam(), nickname),
                "username", Component.literal(player.getGameProfile().name())
            )))
            .orElse(name);
    }

    /**
     * Sends everyone the player's current tab list name, if they're online.
     */
    public static void refresh(MinecraftServer server, UUID id) {
        final var player = server.getPlayerList().getPlayer(id);
        if (player != null) {
            TabList.refresh(player);
        }
    }
}
