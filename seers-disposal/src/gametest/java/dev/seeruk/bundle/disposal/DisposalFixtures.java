package dev.seeruk.bundle.disposal;

import dev.seeruk.bundle.core.config.DistConfigs;
import dev.seeruk.bundle.core.config.ModConfig;

/**
 * Shared config for Disposal's GameTests.
 */
public final class DisposalFixtures {
    /**
     * The shipped config's messages.
     */
    public static final DisposalConfig.Messages MESSAGES =
        DistConfigs.read(SeersDisposal.MOD_ID, ModConfig.CONFIG, DisposalConfig.CODEC).messages();

    private DisposalFixtures() {}
}
