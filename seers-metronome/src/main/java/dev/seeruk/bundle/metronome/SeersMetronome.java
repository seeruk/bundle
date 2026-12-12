package dev.seeruk.bundle.metronome;

import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Optional;

public class SeersMetronome implements ModInitializer {
    public static final String MOD_ID = "seers-metronome";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static volatile Optional<Alarm> alarm = Optional.empty();

    /**
     * This system's alarm, if it has one.
     */
    public static Optional<Alarm> alarm() {
        return alarm;
    }

    @Override
    public void onInitialize() {
        if (Util.getPlatform() != Util.OS.OSX) {
            LOGGER.info("Not needed, as this isn't macOS");
            return;
        }

        try {
            alarm = Optional.of(Alarm.start());
            LOGGER.info("Initialized");
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Couldn't set up a precise timer, so ticks might start late", e);
        }
    }
}
