package dev.seeruk.bundle.discord.config;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.JavaOps;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import dev.seeruk.bundle.discord.SeersDiscord;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DiscordConfigTest {
    private static final Map<String, Object> EVENT = Map.of(
        "enabled", true,
        "format", "${display_name}",
        "colour", "yellow"
    );

    // Every event, as it's written in config
    private static final Map<String, Object> EVENTS = Map.ofEntries(
        Map.entry("join", EVENT),
        Map.entry("quit", EVENT),
        Map.entry("death", EVENT),
        Map.entry(
            "advancement", Map.of(
                "enabled", true,
                "format", "${message}",
                "description_format", "${description}",
                "summary_format", "${display_name} completed ${count} advancements",
                "colour", "green",
                "challenge_colour", "dark_purple"
            )
        ),
        Map.entry("afk", EVENT),
        Map.entry("afk_return", EVENT),
        Map.entry("digest_published", EVENT),
        Map.entry("leaders_changed", EVENT),
        Map.entry(
            "leaders_period_ended", Map.of(
                "enabled", true,
                "format", "${period}",
                "continued_format", "${period} (cont.)",
                "line_format", "${category}: ${display_name}",
                "colour", "gold"
            )
        ),
        Map.entry("resource_zones_reset", EVENT),
        Map.entry("server_start", EVENT),
        Map.entry("server_stop", EVENT)
    );

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void readsTheShippedConfig() {
        assertDoesNotThrow(() -> DistConfigs.read(SeersDiscord.MOD_ID, ModConfig.CONFIG, DiscordConfig.CODEC));
    }

    static Stream<Arguments> shouldReadChannelIds() {
        return Stream.of(
            Arguments.of("Reads an ID written as text", "1234567890123456789", "1234567890123456789"),
            Arguments.of("Reads an ID written as a number", 1234567890123456789L, "1234567890123456789"),
            Arguments.of("Reads a blank ID, as it's not set yet", "", "")
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void shouldReadChannelIds(final String description, final Object channelId, final String expected) {
        assertEquals(expected, parse(channelId).getOrThrow().channelId());
    }

    @Test
    void shouldRefuseChannelIdsThatAreNotIds() {
        assertTrue(parse("#general").isError());
    }

    @Test
    void shouldRefuseChannelIdsTooLongToBeIds() {
        // e.g. two IDs pasted together
        assertTrue(parse("12345678901234567891234567890123456789").isError());
    }

    @Test
    void shouldHideTheTokenWhenPrinted() {
        final var parsed = parse("123").getOrThrow();
        final var config = new DiscordConfig("secret-token", "123", parsed.discord(), parsed.game());

        assertFalse(config.toString().contains("secret-token"));
    }

    private static DataResult<DiscordConfig> parse(Object channelId) {
        return DiscordConfig.CODEC.parse(
            JavaOps.INSTANCE, Map.of(
                "bot_token", "token",
                "channel_id", channelId,
                "discord", Map.of(
                    "server", Map.of("name", "Minecraft Server", "avatar", ""),
                    "chat", "${message}",
                    "emote", "_${message}_",
                    "events", EVENTS,
                    "commands", Map.of(
                        "public_replies", false,
                        "players", Map.of("enabled", true),
                        "status", Map.of("enabled", true)
                    )
                ),
                "game", Map.of(
                    "chat", "${display_name}: ${message}",
                    "reply", "${message}",
                    "labels", Map.of(
                        "image", "[image]",
                        "file", "[file: ${name}]",
                        "sticker", "[sticker: ${name}]",
                        "spoiler", "[spoiler]"
                    )
                )
            )
        );
    }
}
