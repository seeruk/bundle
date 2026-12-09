package dev.seeruk.bundle.nicks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;

/**
 * @param tabListName A nicknamed player's name in the tab list. {@code ${nickname}} is their
 *                    nickname, and {@code ${username}} is their username.
 * @param messages    What players are told about nicknames.
 */
public record NicksConfig(TextTemplate tabListName, Messages messages) {
    public static final Codec<NicksConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        TextTemplate.CODEC.fieldOf("tab_list_name").forGetter(NicksConfig::tabListName),
        Messages.CODEC.fieldOf("messages").forGetter(NicksConfig::messages)
    ).apply(instance, NicksConfig::new));

    /**
     * @param set                   Shown when a player sets their nickname, with
     *                              {@code ${nickname}} for it.
     * @param reset                 Shown when a player resets their nickname.
     * @param noNickname            Shown when a player resets their nickname, but doesn't have one.
     * @param blank                 Shown when a new nickname is blank.
     * @param surroundingWhitespace Shown when a new nickname starts or ends with spaces.
     * @param invisibleCharacters   Shown when a new nickname has invisible characters in it.
     * @param tooLong               Shown when a new nickname is too long. {@code ${max_length}} is
     *                              the most characters a nickname can have, and {@code ${length}}
     *                              is how many it has.
     * @param tooManyAccents        Shown when a new nickname has too many accents on one
     *                              character. {@code ${max_accents}} is the most one character
     *                              can have.
     * @param usernameTaken         Shown when a new nickname is another player's username, or
     *                              looks like it.
     * @param nicknameTaken         Shown when a new nickname is another player's nickname, or
     *                              looks like it.
     * @param released              Sent to a player whose nickname is reset, as a new player's
     *                              joined with a username that it is, or looks like.
     */
    public record Messages(
        TextTemplate set,
        TextTemplate reset,
        TextTemplate noNickname,
        TextTemplate blank,
        TextTemplate surroundingWhitespace,
        TextTemplate invisibleCharacters,
        TextTemplate tooLong,
        TextTemplate tooManyAccents,
        TextTemplate usernameTaken,
        TextTemplate nicknameTaken,
        TextTemplate released
    ) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("set").forGetter(Messages::set),
            TextTemplate.CODEC.fieldOf("reset").forGetter(Messages::reset),
            TextTemplate.CODEC.fieldOf("no_nickname").forGetter(Messages::noNickname),
            TextTemplate.CODEC.fieldOf("blank").forGetter(Messages::blank),
            TextTemplate.CODEC.fieldOf("surrounding_whitespace").forGetter(Messages::surroundingWhitespace),
            TextTemplate.CODEC.fieldOf("invisible_characters").forGetter(Messages::invisibleCharacters),
            TextTemplate.CODEC.fieldOf("too_long").forGetter(Messages::tooLong),
            TextTemplate.CODEC.fieldOf("too_many_accents").forGetter(Messages::tooManyAccents),
            TextTemplate.CODEC.fieldOf("username_taken").forGetter(Messages::usernameTaken),
            TextTemplate.CODEC.fieldOf("nickname_taken").forGetter(Messages::nicknameTaken),
            TextTemplate.CODEC.fieldOf("released").forGetter(Messages::released)
        ).apply(instance, Messages::new));
    }
}
