package dev.seeruk.bundle.shulkers;

import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

public class ShulkersConfigTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void readsTheShippedConfig() {
        assertDoesNotThrow(() -> DistConfigs.read(SeersShulkers.MOD_ID, ModConfig.CONFIG, ShulkersConfig.CODEC));
    }
}
