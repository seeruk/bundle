package dev.seeruk.bundle.metrics;

import com.mojang.serialization.JsonOps;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class MetricsConfigTest {
    @Test
    void shippedConfigOnlyLetsTheSameMachineIn() {
        final var config = DistConfigs.read(SeersMetrics.MOD_ID, ModConfig.CONFIG, MetricsConfig.CODEC);

        assertEquals("127.0.0.1", config.host());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 65536})
    void refusesPortsThatDontExist(int port) {
        final var config = MetricsConfig.CODEC.encodeStart(JsonOps.INSTANCE, new MetricsConfig("127.0.0.1", 25590))
            .getOrThrow()
            .getAsJsonObject();
        config.addProperty("port", port);

        assertTrue(MetricsConfig.CODEC.parse(JsonOps.INSTANCE, config).error().isPresent());
    }
}
