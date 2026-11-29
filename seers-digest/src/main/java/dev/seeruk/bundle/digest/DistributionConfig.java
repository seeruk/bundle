package dev.seeruk.bundle.digest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;

/**
 * How issues get to players, from {@code distribution.yml}.
 *
 * @param announcement    What's sent to everyone when an issue's published.
 * @param copiesPerPlayer How many copies of the latest issue each player can take from lecterns,
 *                        or 0 for as many as they like.
 */
public record DistributionConfig(Announcement announcement, int copiesPerPlayer) {
    /** The name of the distribution config file, i.e. {@code distribution.yml}. */
    public static final String FILE = "distribution";

    public static final Codec<DistributionConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Announcement.CODEC.fieldOf("announcement").forGetter(DistributionConfig::announcement),
        Codec.intRange(0, Integer.MAX_VALUE).fieldOf("copies_per_player").forGetter(DistributionConfig::copiesPerPlayer)
    ).apply(instance, DistributionConfig::new));

    /**
     * @param enabled Whether it's sent at all.
     * @param format  The message, with {@code ${title}} and {@code ${number}}.
     */
    public record Announcement(boolean enabled, TextTemplate format) {
        public static final Codec<Announcement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("enabled").forGetter(Announcement::enabled),
            TextTemplate.CODEC.fieldOf("format").forGetter(Announcement::format)
        ).apply(instance, Announcement::new));
    }
}
