package dev.seeruk.bundle.core.storage;

import net.minecraft.world.level.saveddata.SavedData;

/**
 * Saved data that holds one value, replaced whole when it changes.
 */
final class Holder<T> extends SavedData {
    // Volatile, as the value can be read from any level's thread
    volatile T value;

    Holder(T value) {
        this.value = value;
    }

    T value() {
        return value;
    }
}
