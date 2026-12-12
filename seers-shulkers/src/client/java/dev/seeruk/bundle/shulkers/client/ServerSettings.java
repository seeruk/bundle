package dev.seeruk.bundle.shulkers.client;

import dev.seeruk.bundle.shulkers.network.SettingsPayload;

/**
 * Which features the server has turned on. They're all off on servers without Seer's Shulkers.
 */
final class ServerSettings {
    private static final SettingsPayload OFF = new SettingsPayload(false, false);

    private static SettingsPayload settings = OFF;

    private ServerSettings() {}

    static void set(SettingsPayload settings) {
        ServerSettings.settings = settings;
    }

    static void reset() {
        settings = OFF;
    }

    /**
     * Whether shulker boxes can be opened without placing them.
     */
    static boolean opening() {
        return settings.opening();
    }

    /**
     * Whether shulkers can be dyed.
     */
    static boolean dyeing() {
        return settings.dyeing();
    }
}
