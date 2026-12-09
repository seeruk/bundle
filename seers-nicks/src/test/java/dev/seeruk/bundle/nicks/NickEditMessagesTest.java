package dev.seeruk.bundle.nicks;

import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class NickEditMessagesTest {
    private static NicksConfig.Messages messages;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        messages = new NicksConfig.Messages(
            TextTemplate.parse("Set: ${nickname}"),
            TextTemplate.parse("Reset"),
            TextTemplate.parse("No nickname"),
            TextTemplate.parse("Blank"),
            TextTemplate.parse("Surrounding whitespace"),
            TextTemplate.parse("Invisible characters"),
            TextTemplate.parse("Too long: ${length} of ${max_length}"),
            TextTemplate.parse("Too many accents: ${max_accents}"),
            TextTemplate.parse("Username taken"),
            TextTemplate.parse("Nickname taken"),
            TextTemplate.parse("Released")
        );
    }

    @Test
    void shouldFillInThePrefixedNicknameWhenSet() {
        final var result = new NickEditResult.Edited(Optional.empty(), Optional.of(Component.literal("Seer")));

        assertEquals("Set: " + Nickname.PREFIX + "Seer", NickEditMessages.of(result, messages).getString());
    }

    @Test
    void shouldReturnResetWhenThereIsNoNicknameNow() {
        final var result = new NickEditResult.Edited(Optional.of(Component.literal("Seer")), Optional.empty());

        assertEquals("Reset", NickEditMessages.of(result, messages).getString());
    }

    @Test
    void shouldFillInTheLengthsWhenTooLong() {
        final var result = new NickEditResult.MaxLengthExceeded(15, Component.literal("a".repeat(20)));

        assertEquals("Too long: 20 of 15", NickEditMessages.of(result, messages).getString());
    }

    @Test
    void shouldReturnEachFailuresMessage() {
        assertEquals("Blank", NickEditMessages.of(new NickEditResult.BlankName(), messages).getString());
        assertEquals(
            "Surrounding whitespace",
            NickEditMessages.of(new NickEditResult.SurroundingWhitespace(), messages).getString()
        );
        assertEquals(
            "Invisible characters",
            NickEditMessages.of(new NickEditResult.InvisibleCharacters(), messages).getString()
        );
        assertEquals("Username taken", NickEditMessages.of(new NickEditResult.UsernameTaken("Seer"), messages).getString());
        assertEquals("Nickname taken", NickEditMessages.of(new NickEditResult.NicknameTaken("Seer"), messages).getString());
        assertEquals("No nickname", NickEditMessages.of(new NickEditResult.NoNickname(), messages).getString());
    }

    @Test
    void shouldFillInTheMostAccentsAllowed() {
        assertEquals("Too many accents: 2", NickEditMessages.of(new NickEditResult.TooManyMarks(2), messages).getString());
    }
}
