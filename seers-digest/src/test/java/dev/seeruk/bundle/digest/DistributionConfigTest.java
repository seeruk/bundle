package dev.seeruk.bundle.digest;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.JavaOps;
import dev.seeruk.bundle.core.config.DistConfigs;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DistributionConfigTest {
    // A config with everything it needs, with the given settings replacing those
    private static DataResult<DistributionConfig> parse(Map<String, Object> settings) {
        final var config = new HashMap<String, Object>(Map.of(
            "announcement", Map.of("enabled", true, "format", "${title} #${number} is out"),
            "copies_per_player", 1
        ));
        config.putAll(settings);
        return DistributionConfig.CODEC.parse(JavaOps.INSTANCE, config);
    }

    @Test
    void readsTheShippedConfig() {
        assertDoesNotThrow(() -> DistConfigs.read(SeersDigest.MOD_ID, DistributionConfig.FILE, DistributionConfig.CODEC));
    }

    @Test
    void readsEverySetting() {
        final var config = parse(Map.of("copies_per_player", 3)).getOrThrow();

        assertTrue(config.announcement().enabled());
        assertEquals("${title} #${number} is out", config.announcement().format().template());
        assertEquals(3, config.copiesPerPlayer());
    }

    @Test
    void refusesCopiesBelowZero() {
        assertTrue(parse(Map.of("copies_per_player", 0)).isSuccess());
        assertTrue(parse(Map.of("copies_per_player", -1)).isError());
    }
}
