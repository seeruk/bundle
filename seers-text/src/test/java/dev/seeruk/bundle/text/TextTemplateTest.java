package dev.seeruk.bundle.text;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static dev.seeruk.bundle.core.testing.TextChunks.flatList;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class TextTemplateTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void fillsInPlaceholders() {
        final var template = TextTemplate.parse("${player} is now AFK");

        assertEquals("Seer is now AFK", template.format(Map.of("player", Component.literal("Seer"))).getString());
    }

    @Test
    void keepsTheValuesStyle() {
        final var name = Component.literal("Seer").withStyle(ChatFormatting.RED);
        final var formatted = TextTemplate.parse("<yellow>${player} is now AFK</yellow>").format(Map.of(
            "player",
            name
        ));

        final var parts = flatList(formatted);
        assertEquals("Seer", parts.getFirst().getString());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.RED), parts.getFirst().getStyle().getColor());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.YELLOW), parts.getLast().getStyle().getColor());
    }

    @Test
    void canBeUsedMoreThanOnce() {
        final var template = TextTemplate.parse("${player}");

        assertEquals("Seer", template.format(Map.of("player", Component.literal("Seer"))).getString());
        assertEquals("Elliot", template.format(Map.of("player", Component.literal("Elliot"))).getString());
    }

    @Test
    void showsValuesAsTheyAreRatherThanAsTags() {
        final var formatted = TextTemplate.parse("${message}").format(Map.of(
            "message",
            Component.literal("<red>Hello</red>")
        ));

        assertEquals("<red>Hello</red>", formatted.getString());
        assertEquals(null, flatList(formatted).getFirst().getStyle().getColor());
    }

    @Test
    void leavesAngleBracketsThatArentTagsAsWritten() {
        // e.g. a name in angle brackets, like players' chat
        final var formatted = TextTemplate.parse("<blue><${player}></blue>").format(Map.of(
            "player",
            Component.literal("Seer")
        ));

        assertEquals("<Seer>", formatted.getString());
        flatList(formatted).forEach(part -> assertEquals(
            TextColor.fromLegacyFormat(ChatFormatting.BLUE),
            part.getStyle().getColor()
        ));
    }

    @Test
    void leavesPlaceholdersWithoutValuesAsWritten() {
        assertEquals("${other} is now AFK", TextTemplate.parse("${other} is now AFK").format(Map.of()).getString());
    }

    @Test
    void listsItsPlaceholdersInOrder() {
        final var template = TextTemplate.parse("<gold>${player}</gold> mined ${miner.total|plural:block}");

        assertEquals(List.of("player", "miner.total|plural:block"), template.placeholders());
    }

    @Test
    void fillsInPlaceholdersNamedWithFilters() {
        final var template = TextTemplate.parse("${miner.total|plural:block:blocks}");

        assertEquals(
            "4 blocks",
            template.format(Map.of("miner.total|plural:block:blocks", Component.literal("4 blocks"))).getString()
        );
    }

    @Test
    void keepsTheTemplateAsWritten() {
        assertEquals("<yellow>${player}</yellow>", TextTemplate.parse("<yellow>${player}</yellow>").template());
    }
}
