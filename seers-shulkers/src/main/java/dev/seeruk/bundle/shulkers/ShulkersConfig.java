package dev.seeruk.bundle.shulkers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * @param unpacking Crafting empty shulker boxes back into shulker shells.
 * @param opening   Opening shulker boxes in the inventory or ender chest, without placing them.
 * @param dyeing    Using dyes on shulkers to change their colour.
 */
public record ShulkersConfig(Unpacking unpacking, Opening opening, Dyeing dyeing) {
    public static final Codec<ShulkersConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Unpacking.CODEC.fieldOf("unpacking").forGetter(ShulkersConfig::unpacking),
        Opening.CODEC.fieldOf("opening").forGetter(ShulkersConfig::opening),
        Dyeing.CODEC.fieldOf("dyeing").forGetter(ShulkersConfig::dyeing)
    ).apply(instance, ShulkersConfig::new));

    /**
     * @param enabled Whether shulker boxes can be unpacked at all.
     */
    public record Unpacking(boolean enabled) {
        public static final Codec<Unpacking> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("enabled").forGetter(Unpacking::enabled)
        ).apply(instance, Unpacking::new));
    }

    /**
     * @param enabled Whether shulker boxes can be opened without placing them.
     */
    public record Opening(boolean enabled) {
        public static final Codec<Opening> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("enabled").forGetter(Opening::enabled)
        ).apply(instance, Opening::new));
    }

    /**
     * @param enabled Whether shulkers can be dyed at all.
     */
    public record Dyeing(boolean enabled) {
        public static final Codec<Dyeing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("enabled").forGetter(Dyeing::enabled)
        ).apply(instance, Dyeing::new));
    }
}
