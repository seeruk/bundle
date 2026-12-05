package dev.seeruk.bundle.itemtext;

import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;

/**
 * Shared config for Item Text's GameTests.
 */
public final class ItemTextFixtures {
    /**
     * The shipped config.
     */
    public static final ItemTextConfig CONFIG = DistConfigs.read(SeersItemText.MOD_ID, ModConfig.CONFIG, ItemTextConfig.CODEC);

    private ItemTextFixtures() {}
}
