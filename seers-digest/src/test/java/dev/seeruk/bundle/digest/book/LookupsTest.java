package dev.seeruk.bundle.digest.book;

import dev.seeruk.bundle.core.testing.TextChunks;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class LookupsTest {
    private static final TextTemplate NAME_HOVER = TextTemplate.parse("Username: ${username}");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    // The name's tooltip, as plain text, or null if it has none
    private static String hover(Component name) {
        return TextChunks.hoverText(name.getStyle()).orElse(null);
    }

    @Test
    void showsTheUsernameOfAPlayerShownByAnotherName() {
        final var nickname = Component.literal("Seer");
        final var name = Lookups.name(nickname, Optional.of(nickname), Optional.of("Alex"), NAME_HOVER);

        assertEquals("Seer", name.getString());
        assertEquals("Username: Alex", hover(name));
    }

    @Test
    void showsNoUsernameForAPlayerShownByTheirUsername() {
        final var username = Component.literal("Alex");

        assertNull(hover(Lookups.name(username, Optional.empty(), Optional.of("Alex"), NAME_HOVER)));
        assertNull(hover(Lookups.name(username, Optional.of(username), Optional.of("Alex"), NAME_HOVER)));
    }

    @Test
    void showsNoUsernameIfItsNotKnown() {
        final var nickname = Component.literal("Seer");

        assertNull(hover(Lookups.name(nickname, Optional.of(nickname), Optional.empty(), NAME_HOVER)));
    }
}
