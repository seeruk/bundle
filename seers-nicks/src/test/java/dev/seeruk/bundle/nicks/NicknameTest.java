package dev.seeruk.bundle.nicks;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

public class NicknameTest {
    private static final Predicate<String> USERNAMES = name -> name.equalsIgnoreCase("Taken");
    private static final Predicate<String> NICKNAMES = name -> name.equalsIgnoreCase("Nicked");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Nested
    class Validate {
        static Stream<Arguments> shouldAllow() {
            return Stream.of(
                Arguments.of("Allows a short nickname", Component.literal("Seer"), false),
                Arguments.of("Allows the maximum length", Component.literal("a".repeat(Nickname.MAX_LENGTH)), false),
                Arguments.of(
                    "Styling doesn't count towards the length",
                    Component.literal("a".repeat(Nickname.MAX_LENGTH)).withStyle(ChatFormatting.RED),
                    false
                ),
                Arguments.of(
                    "Emoji only count once towards the length",
                    Component.literal("😀".repeat(Nickname.MAX_LENGTH)),
                    false
                ),
                Arguments.of("Allows whitespace inside a nickname", Component.literal("Seer is Testing"), false),
                Arguments.of("Allows admins to use other players' usernames", Component.literal("Taken"), true),
                Arguments.of("Allows admins to use other players' nicknames", Component.literal("Nicked"), true)
            );
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource
        void shouldAllow(final String description, final Component name, final boolean trusted) {
            assertEquals(Optional.empty(), Nickname.validate(name, trusted, USERNAMES, NICKNAMES));
        }

        static Stream<Arguments> shouldRefuse() {
            final var tooLong = Component.literal("a".repeat(Nickname.MAX_LENGTH + 1));
            return Stream.of(
                Arguments.of("Refuses an empty nickname", Component.empty(), new NickEditResult.BlankName()),
                Arguments.of("Refuses a blank nickname", Component.literal("   "), new NickEditResult.BlankName()),
                Arguments.of(
                    "Refuses a nickname of only non-breaking spaces",
                    Component.literal("\u00A0"),
                    new NickEditResult.BlankName()
                ),
                Arguments.of(
                    "Refuses a trailing non-breaking space",
                    Component.literal("Seer\u202F"),
                    new NickEditResult.SurroundingWhitespace()
                ),
                Arguments.of(
                    "Refuses leading whitespace",
                    Component.literal(" Seer"),
                    new NickEditResult.SurroundingWhitespace()
                ),
                Arguments.of(
                    "Refuses trailing whitespace, even from formatting",
                    Component.literal("Seer").append(Component.literal(" ").withStyle(ChatFormatting.RED)),
                    new NickEditResult.SurroundingWhitespace()
                ),
                Arguments.of(
                    "Refuses a nickname that's only a zero-width space",
                    Component.literal("\u200B"),
                    new NickEditResult.InvisibleCharacters()
                ),
                Arguments.of(
                    "Refuses another player's username with a zero-width space in it",
                    Component.literal("Tak\u200Ben"),
                    new NickEditResult.InvisibleCharacters()
                ),
                Arguments.of(
                    "Refuses a right-to-left override",
                    Component.literal("\u202ESeer"),
                    new NickEditResult.InvisibleCharacters()
                ),
                Arguments.of(
                    "Refuses a Hangul filler, which shows nothing",
                    Component.literal("\u3164"),
                    new NickEditResult.InvisibleCharacters()
                ),
                Arguments.of(
                    "Refuses accents piled up on one character",
                    Component.literal("Se\u0351\u0357\u0363\u036Eer"),
                    new NickEditResult.TooManyMarks(3)
                ),
                Arguments.of(
                    "Refuses a nickname over the maximum length",
                    tooLong,
                    new NickEditResult.MaxLengthExceeded(Nickname.MAX_LENGTH, tooLong)
                ),
                Arguments.of(
                    "Refuses another player's username",
                    Component.literal("Taken"),
                    new NickEditResult.UsernameTaken("Taken")
                ),
                Arguments.of(
                    "Refuses another player's username in a different case",
                    Component.literal("TAKEN"),
                    new NickEditResult.UsernameTaken("TAKEN")
                ),
                Arguments.of(
                    "Refuses another player's nickname in a different case",
                    Component.literal("NICKED"),
                    new NickEditResult.NicknameTaken("NICKED")
                )
            );
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource
        void shouldRefuse(final String description, final Component name, final NickEditResult.Failure expected) {
            assertEquals(Optional.of(expected), Nickname.validate(name, false, USERNAMES, NICKNAMES));
        }

        @Test
        void refusesInvisibleCharactersFromAdminsToo() {
            assertEquals(
                Optional.of(new NickEditResult.InvisibleCharacters()),
                Nickname.validate(Component.literal("Se\u200Ber"), true, USERNAMES, NICKNAMES)
            );
        }
    }

    @Nested
    class Skeleton {
        static Stream<Arguments> shouldMatchLookalikes() {
            return Stream.of(
                Arguments.of("Ignores case", "SeerUK", "seeruk"),
                Arguments.of("Folds letters with no upper case of their own", "Straße", "STRASSE"),
                Arguments.of("Ignores accents", "Séér", "Seer"),
                Arguments.of("Ignores accents written as separate marks", "Se\u0301er", "Seer"),
                Arguments.of("Reads Cyrillic lookalikes as Latin", "\u0405\u0435\u0435r", "Seer"),
                Arguments.of("Reads Greek lookalikes as Latin", "\u039Fsc\u03B1r", "Oscar"),
                Arguments.of("Reads Greek lookalikes that decompose as Latin", "\u03F2at", "cat"),
                Arguments.of("Reads full-width letters as Latin", "\uFF33eer", "Seer"),
                Arguments.of("Ignores zero-width spaces", "Se\u200Ber", "Seer"),
                Arguments.of("Ignores Hangul fillers", "Seer\u3164", "Seer")
            );
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource
        void shouldMatchLookalikes(final String description, final String name, final String lookalike) {
            assertEquals(Nickname.skeleton(name), Nickname.skeleton(lookalike));
        }

        static Stream<Arguments> shouldTellApart() {
            return Stream.of(
                Arguments.of("Different letters", "Seer", "Sear"),
                Arguments.of("A digit and the letter it looks like", "B0b", "Bob"),
                Arguments.of("Cyrillic letters that don't look like Latin ones", "\u0416eer", "Seer")
            );
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource
        void shouldTellApart(final String description, final String name, final String other) {
            assertNotEquals(Nickname.skeleton(name), Nickname.skeleton(other));
        }
    }
}
