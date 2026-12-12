package dev.seeruk.bundle.core.names;

import com.mojang.serialization.JavaOps;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Which players a selection matches is tested in PlayerSelectionGameTest, as it needs a server
public class PlayerSelectionTest {
    @Test
    void roundTrips() {
        final var entries = List.of("00000000-0000-0000-0000-000000000001", "Seer");
        final var encoded = PlayerSelection.CODEC.encodeStart(
            JavaOps.INSTANCE,
            PlayerSelection.of(entries)
        ).getOrThrow();
        final var decoded = PlayerSelection.CODEC.parse(JavaOps.INSTANCE, encoded).getOrThrow();

        assertEquals(entries, decoded.entries());
    }

    static Stream<Arguments> shouldRefuseInvalidEntries() {
        return Stream.of(
            Arguments.of("Refuses an empty entry", List.of("Seer", "")),
            Arguments.of("Refuses a username with a space", List.of("Seer UK")),
            Arguments.of("Refuses a username that's too long", List.of("seventeen_letters")),
            Arguments.of("Refuses a UUID that's cut short", List.of("00000000-0000-0000-0000")),
            Arguments.of("Refuses a UUID with a digit missing", List.of("00000000-0000-0000-0000-00000000001"))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void shouldRefuseInvalidEntries(final String description, final List<String> entries) {
        assertTrue(PlayerSelection.CODEC.parse(JavaOps.INSTANCE, entries).isError());
        assertThrows(IllegalArgumentException.class, () -> PlayerSelection.of(entries));
    }
}
