package dev.seeruk.bundle.discord.api;

import dev.seeruk.bundle.discord.DiscordBot;

import java.util.Optional;

/**
 * Discord's public API for checking whether the bot's working.
 *
 * @param connected      Whether the bot's connected to Discord, and can send messages.
 * @param unsentMessages How many messages couldn't be sent to Discord since the bot started.
 */
public record DiscordStatus(boolean connected, long unsentMessages) {
    /**
     * Returns the bot's current status, or empty if it isn't set up, or the server isn't running.
     * It can be called from any thread.
     */
    public static Optional<DiscordStatus> current() {
        return DiscordBot.status();
    }
}
