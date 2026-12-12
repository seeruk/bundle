package dev.seeruk.bundle.shulkers.network;

import dev.seeruk.bundle.shulkers.ShulkersConfig;
import dev.seeruk.bundle.shulkers.ShulkersConfig.Dyeing;
import dev.seeruk.bundle.shulkers.ShulkersConfig.Opening;
import dev.seeruk.bundle.shulkers.ShulkersConfig.Unpacking;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SettingsPayloadTest {
    @Test
    void saysWhichFeaturesAreTurnedOn() {
        assertEquals(new SettingsPayload(true, false), SettingsPayload.of(config(true, false)));
        assertEquals(new SettingsPayload(false, true), SettingsPayload.of(config(false, true)));
    }

    private static ShulkersConfig config(boolean opening, boolean dyeing) {
        return new ShulkersConfig(new Unpacking(true), new Opening(opening), new Dyeing(dyeing));
    }
}
