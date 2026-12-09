package dev.seeruk.bundle.nicks;

import dev.seeruk.bundle.text.TextComponents;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * What to tell a player after editing a nickname.
 */
public final class NickEditMessages {
    private NickEditMessages() {}

    /**
     * The message for the result of editing the player's nickname, with their new nickname if it
     * was set.
     *
     * @param result   The result of editing the nickname.
     * @param messages The config's messages.
     */
    public static Component of(NickEditResult result, NicksConfig.Messages messages) {
        return switch (result) {
            case NickEditResult.Edited edited -> edited.edited()
                .map(nickname -> messages.set().format(Map.of("nickname", Nickname.prefixed(nickname))))
                .orElseGet(() -> messages.reset().format(Map.of()));
            case NickEditResult.BlankName _ -> messages.blank().format(Map.of());
            case NickEditResult.SurroundingWhitespace _ -> messages.surroundingWhitespace().format(Map.of());
            case NickEditResult.InvisibleCharacters _ -> messages.invisibleCharacters().format(Map.of());
            case NickEditResult.TooManyMarks failure -> messages.tooManyAccents().format(Map.of(
                "max_accents", Component.literal(String.valueOf(failure.maxMarks()))
            ));
            case NickEditResult.MaxLengthExceeded failure -> messages.tooLong().format(Map.of(
                "max_length", Component.literal(String.valueOf(failure.maxNameLength())),
                "length", Component.literal(String.valueOf(TextComponents.length(failure.name().getString())))
            ));
            case NickEditResult.UsernameTaken _ -> messages.usernameTaken().format(Map.of());
            case NickEditResult.NicknameTaken _ -> messages.nicknameTaken().format(Map.of());
            case NickEditResult.NoNickname _ -> messages.noNickname().format(Map.of());
        };
    }
}
