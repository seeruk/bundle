package dev.seeruk.bundle.discord;

import dev.seeruk.bundle.digest.api.DigestEvents;
import dev.seeruk.bundle.discord.config.EventsConfig;

/**
 * Sends issues of Seer's Digest being published to Discord. Seer's Digest is optional, so this is
 * its own class, which is only loaded (and so only needs the Digest mod) if that mod is.
 */
final class DigestEventsBridge {
    private DigestEventsBridge() {}

    static void register(EventsConfig events) {
        DigestEvents.PUBLISHED.register((server, issue) ->
            DiscordRelay.digestPublished(issue.number(), issue.title(), events).ifPresent(DiscordBot::send));
    }
}
