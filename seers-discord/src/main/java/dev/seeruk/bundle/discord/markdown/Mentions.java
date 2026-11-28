package dev.seeruk.bundle.discord.markdown;

import java.util.Map;

/**
 * The names of what a message from Discord mentions, by their IDs.
 *
 * @param users    Users' names as shown in the bot's server, e.g. their nickname.
 * @param roles    Roles' names.
 * @param channels Channels' names.
 */
public record Mentions(Map<Long, String> users, Map<Long, String> roles, Map<Long, String> channels) {
    public static final Mentions NONE = new Mentions(Map.of(), Map.of(), Map.of());
}
