package dev.seeruk.bundle.afk;

import com.mojang.serialization.JsonOps;
import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AfkConfigTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void readsTheShippedConfig() {
        assertDoesNotThrow(() -> DistConfigs.read(SeersAfk.MOD_ID, ModConfig.CONFIG, AfkConfig.CODEC));
    }

    @Test
    void acceptsTimeoutsUpToTheMostThatFitInTicks() {
        final var defaults = DistConfigs.read(SeersAfk.MOD_ID, ModConfig.CONFIG, AfkConfig.CODEC);
        final var config = AfkConfig.CODEC.encodeStart(JsonOps.INSTANCE, defaults).getOrThrow().getAsJsonObject();
        final var maxSeconds = Integer.MAX_VALUE / SharedConstants.TICKS_PER_SECOND;

        config.addProperty("timeout_seconds", maxSeconds);
        final var max = AfkConfig.CODEC.parse(JsonOps.INSTANCE, config).getOrThrow();
        assertEquals(maxSeconds * SharedConstants.TICKS_PER_SECOND, max.timeoutTicks());

        config.addProperty("timeout_seconds", maxSeconds + 1);
        assertTrue(AfkConfig.CODEC.parse(JsonOps.INSTANCE, config).error().isPresent());
    }
}
