package dev.seeruk.bundle.resourcezones.particles;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Arrays;

/**
 * A player's own border visibility and fallback particle settings.
 *
 * @param visible   Whether resource zone borders are shown to the player.
 * @param intensity The intensity of fallback particles (when no client renderer is active).
 * @param style     How fallback particles are distributed to mark zones.
 */
public record ParticleSettings(boolean visible, ParticleIntensity intensity, ParticleStyle style) {
    // By default, borders are hidden until a player turns them on.
    public static final ParticleSettings DEFAULTS = new ParticleSettings(false, ParticleIntensity.MEDIUM, ParticleStyle.BAND);

    // Accepts the legacy "off" intensity string so existing player data still loads cleanly
    private static final Codec<ParticleIntensity> INTENSITY_CODEC = Codec.STRING.comapFlatMap(
        name -> {
            if (name.equals("off")) {
                return DataResult.success(DEFAULTS.intensity());
            }
            return Arrays.stream(ParticleIntensity.values())
                .filter(intensity -> intensity.getSerializedName().equals(name))
                .findFirst()
                .map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "Unknown particle intensity: " + name));
        },
        ParticleIntensity::getSerializedName
    );

    public static final Codec<ParticleSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.BOOL.optionalFieldOf("visible", DEFAULTS.visible())
            .forGetter(ParticleSettings::visible),
        INTENSITY_CODEC.optionalFieldOf("intensity", DEFAULTS.intensity())
            .forGetter(ParticleSettings::intensity),
        ParticleStyle.CODEC.optionalFieldOf("style", DEFAULTS.style())
            .forGetter(ParticleSettings::style)
    ).apply(instance, ParticleSettings::new));

    public ParticleSettings withVisible(boolean visible) {
        return new ParticleSettings(visible, intensity, style);
    }

    public ParticleSettings withIntensity(ParticleIntensity intensity) {
        return new ParticleSettings(visible, intensity, style);
    }

    public ParticleSettings withStyle(ParticleStyle style) {
        return new ParticleSettings(visible, intensity, style);
    }
}
