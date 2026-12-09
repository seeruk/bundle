package dev.seeruk.bundle.discord;

import dev.seeruk.bundle.core.names.PlayerNames;
import dev.seeruk.bundle.discord.config.EventsConfig;
import dev.seeruk.bundle.leaders.api.LeaderEvents;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Sends new leaders, and periods' winners, from Seer's Leaders to Discord, when they're worth
 * announcing. Seer's Leaders is optional, so this is its own class, which is only loaded (and so
 * only needs the Leaders mod) if that mod is.
 */
final class LeadersEventsBridge {
    // New leaders found since they were last sent, which are sent together. Only used on the
    // server thread.
    private static final List<MessageEmbed> CHANGED = new ArrayList<>();

    private LeadersEventsBridge() {}

    static void register(EventsConfig events) {
        LeaderEvents.CHANGED.register((server, change) -> addIfAnnounceable(server, change, events));
        LeaderEvents.PERIOD_ENDED.register((server, end) -> sendIfAnnounceable(server, end, events));
    }

    /**
     * Sends the new leaders found since this was last called, packed into as few messages as they
     * fit in, and forgets them, so the next call starts with none.
     */
    static void sendChanges() {
        if (CHANGED.isEmpty()) {
            return;
        }

        WebhookMessage.packed(CHANGED).forEach(DiscordBot::send);
        CHANGED.clear();
    }

    // Adds a change of leader, if it's worth announcing, to be sent with the others found at the
    // same time
    private static void addIfAnnounceable(MinecraftServer server, LeaderEvents.Change change, EventsConfig events) {
        if (!change.announceable()) {
            return;
        }

        final var leader = change.leader().orElseThrow();
        DiscordRelay.leadersChanged(
            leader,
            displayName(server, leader),
            username(server, leader),
            displayName(server, change.previous().orElseThrow()),
            change.title().getString(),
            events
        ).ifPresent(CHANGED::add);
    }

    // Sends a period's winners, if they're worth announcing
    private static void sendIfAnnounceable(MinecraftServer server, LeaderEvents.PeriodEnd end, EventsConfig events) {
        if (!end.announceable()) {
            return;
        }

        final var winners = end.winners().stream()
            .map(winner -> new DiscordRelay.LeadersWinner(
                winner.title().getString(),
                displayName(server, winner.player()),
                username(server, winner.player()),
                winner.displayValue()
            ))
            .toList();
        DiscordRelay.leadersPeriodEnded(end.title().getString(), winners, events).forEach(DiscordBot::send);
    }

    private static String displayName(MinecraftServer server, UUID id) {
        return PlayerNames.displayName(server, id).getString();
    }

    private static String username(MinecraftServer server, UUID id) {
        return PlayerNames.username(server, id).orElse("");
    }
}
