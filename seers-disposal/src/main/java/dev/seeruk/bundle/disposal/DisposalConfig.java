package dev.seeruk.bundle.disposal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;

/**
 * @param title    The disposal inventory's title.
 * @param messages What players are told as they use the disposal inventory.
 */
public record DisposalConfig(TextTemplate title, Messages messages) {
    public static final Codec<DisposalConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        TextTemplate.CODEC.fieldOf("title").forGetter(DisposalConfig::title),
        Messages.CODEC.fieldOf("messages").forGetter(DisposalConfig::messages)
    ).apply(instance, DisposalConfig::new));

    /**
     * @param disposed   Shown when a player's disposed of items. {@code ${count}} is how many.
     * @param spectating Shown when a spectator tries to open the disposal inventory.
     */
    public record Messages(TextTemplate disposed, TextTemplate spectating) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("disposed").forGetter(Messages::disposed),
            TextTemplate.CODEC.fieldOf("spectating").forGetter(Messages::spectating)
        ).apply(instance, Messages::new));
    }
}
