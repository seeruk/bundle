package dev.seeruk.bundle.shulkers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * @param unpacking Crafting empty shulker boxes back into shulker shells.
 */
public record ShulkersConfig(Unpacking unpacking) {
    public static final Codec<ShulkersConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Unpacking.CODEC.fieldOf("unpacking").forGetter(ShulkersConfig::unpacking)
    ).apply(instance, ShulkersConfig::new));

    /**
     * @param enabled Whether shulker boxes can be unpacked at all.
     */
    public record Unpacking(boolean enabled) {
        public static final Codec<Unpacking> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("enabled").forGetter(Unpacking::enabled)
        ).apply(instance, Unpacking::new));
    }
}
