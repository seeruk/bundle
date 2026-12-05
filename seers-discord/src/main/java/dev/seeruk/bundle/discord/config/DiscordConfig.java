package dev.seeruk.bundle.discord.config;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.discord.DiscordTemplate;
import dev.seeruk.bundle.text.TextTemplate;

/**
 * @param botToken  The bot's token, which it logs in with.
 * @param channelId The ID of the channel the bot should bridge chat with.
 * @param discord   How everything shown in Discord looks.
 * @param game      How everything shown in game looks.
 */
public record DiscordConfig(String botToken, String channelId, DiscordSettings discord, GameSettings game) {
    // Discord IDs are numbers, which YAML reads as numbers unless they're quoted, so either is fine
    private static final Codec<String> ID_CODEC = Codec.withAlternative(Codec.STRING, Codec.LONG, String::valueOf)
        .validate(id -> {
            if (!id.isEmpty() && !isId(id)) {
                return DataResult.error(() -> "Not a Discord ID (copy it from Discord): " + id);
            }
            return DataResult.success(id);
        });

    public static final Codec<DiscordConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("bot_token").forGetter(DiscordConfig::botToken),
        ID_CODEC.fieldOf("channel_id").forGetter(DiscordConfig::channelId),
        DiscordSettings.CODEC.fieldOf("discord").forGetter(DiscordConfig::discord),
        GameSettings.CODEC.fieldOf("game").forGetter(DiscordConfig::game)
    ).apply(instance, DiscordConfig::new));

    /**
     * How everything shown in Discord looks, from the server's own name and icon, to players'
     * messages and events. The chat formats can use {@code ${display_name}} for the player's name,
     * as it's shown in chat, and {@code ${message}} for their message.
     *
     * @param server   How the server looks in Discord, where events are sent as it.
     * @param chat     How chat messages are written.
     * @param emote    How emotes (i.e. {@code /me}) are written.
     * @param events   Which events from the game are sent, and how they look.
     * @param commands Which of the bot's slash commands are available.
     */
    public record DiscordSettings(
        ServerConfig server,
        DiscordTemplate chat,
        DiscordTemplate emote,
        EventsConfig events,
        CommandsConfig commands
    ) {
        public static final Codec<DiscordSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ServerConfig.CODEC.fieldOf("server").forGetter(DiscordSettings::server),
            DiscordTemplate.CODEC.fieldOf("chat").forGetter(DiscordSettings::chat),
            DiscordTemplate.CODEC.fieldOf("emote").forGetter(DiscordSettings::emote),
            EventsConfig.CODEC.fieldOf("events").forGetter(DiscordSettings::events),
            CommandsConfig.CODEC.fieldOf("commands").forGetter(DiscordSettings::commands)
        ).apply(instance, DiscordSettings::new));
    }

    /**
     * How everything shown in game from Discord looks. The chat and reply formats can use
     * {@code ${display_name}} for the sender's name in the bot's server, {@code ${username}} for
     * their Discord username, and {@code ${message}} for their message.
     *
     * @param chat   How chat messages are shown. It can also use {@code ${reply}} for where the
     *               reply format goes, if the message is a reply.
     * @param reply  How the message a reply replied to is shown, with its sender and message.
     * @param labels What's shown for things in messages the game can't show.
     */
    public record GameSettings(TextTemplate chat, TextTemplate reply, Labels labels) {
        public static final Codec<GameSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("chat").forGetter(GameSettings::chat),
            TextTemplate.CODEC.fieldOf("reply").forGetter(GameSettings::reply),
            Labels.CODEC.fieldOf("labels").forGetter(GameSettings::labels)
        ).apply(instance, GameSettings::new));
    }

    /**
     * What's shown for things in messages from Discord that the game can't show.
     *
     * @param image   An image attachment.
     * @param file    Any other attachment, with {@code ${name}} for the file's name.
     * @param sticker A sticker, with {@code ${name}} for the sticker's name.
     * @param spoiler A spoiler, in place of what it hides.
     */
    public record Labels(TextTemplate image, TextTemplate file, TextTemplate sticker, TextTemplate spoiler) {
        public static final Codec<Labels> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("image").forGetter(Labels::image),
            TextTemplate.CODEC.fieldOf("file").forGetter(Labels::file),
            TextTemplate.CODEC.fieldOf("sticker").forGetter(Labels::sticker),
            TextTemplate.CODEC.fieldOf("spoiler").forGetter(Labels::spoiler)
        ).apply(instance, Labels::new));
    }

    /**
     * Whether the text is a Discord ID, i.e. digits that fit in a {@code long}, as JDA needs them.
     */
    private static boolean isId(String id) {
        if (!id.chars().allMatch(Character::isDigit)) {
            return false;
        }

        try {
            Long.parseLong(id);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Hides the token, so it can't end up in logs or crash reports.
     */
    @Override
    public String toString() {
        return "DiscordConfig[botToken=" + (botToken.isBlank() ? "" : "<hidden>")
            + ", channelId=" + channelId
            + ", discord=" + discord
            + ", game=" + game + "]";
    }
}
