package dev.seeruk.bundle.core.testing;

import dev.seeruk.bundle.core.names.PlayerNames;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Test utilities for players' names, standing in for a mod that changes them (e.g. to nicknames).
 */
public final class TestNames {
    // The listener only names these players, so it doesn't affect other tests. It's registered when
    // this class loads, which is always before a test renames anyone. Concurrent, as tests run
    // alongside each other.
    private static final Map<UUID, Component> NAMES = new ConcurrentHashMap<>();

    static {
        PlayerNames.NAME.register((server, id) -> Optional.ofNullable(NAMES.get(id)));
    }

    private TestNames() {}

    /**
     * Gives the player a name that {@link PlayerNames} shows them by, in place of their username.
     */
    public static void rename(UUID id, Component name) {
        NAMES.put(id, name);
    }
}
