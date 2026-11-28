package dev.seeruk.bundle.discord.markdown;

import net.fellbaum.jemoji.Emoji;
import net.fellbaum.jemoji.EmojiManager;
import net.fellbaum.jemoji.EmojiType;

import java.util.EnumSet;

/**
 * Utilities for showing emojis from Discord in game.
 */
public final class Emojis {
    // Some emoji are a symbol followed by this invisible variation selector, which asks for the
    // coloured version. Minecraft can't show that, but can show the plain symbol, so it's removed.
    private static final String EMOJI_VARIATION_SELECTOR = "\uFE0F";

    private Emojis() {}

    /**
     * The text with each emoji swapped for its plain Unicode symbol, if Minecraft's font has it, or
     * its Discord name if not, e.g. {@code :smile:}.
     */
    public static String named(String text) {
        return EmojiManager.replaceAllEmojis(text, Emojis::name, EnumSet.of(EmojiType.UNICODE));
    }

    private static String name(Emoji emoji) {
        final var text = emoji.getEmoji();

        // Minecraft's font only covers the first 65,536 characters, which other emoji are past
        if (text.codePoints().allMatch(Character::isBmpCodePoint)) {
            return text.replace(EMOJI_VARIATION_SELECTOR, "");
        }

        // The first is the one Discord shows, e.g. :smile: rather than :D
        return emoji.getDiscordAliases().stream().findFirst().orElse(text);
    }
}
