package dev.seeruk.bundle.propswap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;

/**
 * @param messages What players are told as they use PropSwap.
 */
public record PropSwapConfig(Messages messages) {
    public static final Codec<PropSwapConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Messages.CODEC.fieldOf("messages").forGetter(PropSwapConfig::messages)
    ).apply(instance, PropSwapConfig::new));

    /**
     * @param reminder            Kept in the action bar while PropSwap is on and the player's
     *                            holding a tool it works with.
     * @param enabled             Shown when a player turns PropSwap on.
     * @param disabled            Shown when a player turns PropSwap off.
     * @param disabledWhenIdle    Shown when PropSwap turns itself off after going unused.
     *                            {@code ${minutes}} is how long that takes.
     * @param wallNeedsPostOrSide Shown when a wall's post isn't removed, as the wall would have
     *                            nothing left.
     * @param bedNeeded           Shown when a bed isn't split, as the player has no bed of the same
     *                            kind to pay with. {@code ${bed}} is that kind of bed's name.
     * @param bedSplit            Shown when a bed is split.
     */
    public record Messages(
        TextTemplate reminder,
        TextTemplate enabled,
        TextTemplate disabled,
        TextTemplate disabledWhenIdle,
        TextTemplate wallNeedsPostOrSide,
        TextTemplate bedNeeded,
        TextTemplate bedSplit
    ) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("reminder").forGetter(Messages::reminder),
            TextTemplate.CODEC.fieldOf("enabled").forGetter(Messages::enabled),
            TextTemplate.CODEC.fieldOf("disabled").forGetter(Messages::disabled),
            TextTemplate.CODEC.fieldOf("disabled_when_idle").forGetter(Messages::disabledWhenIdle),
            TextTemplate.CODEC.fieldOf("wall_needs_post_or_side").forGetter(Messages::wallNeedsPostOrSide),
            TextTemplate.CODEC.fieldOf("bed_needed").forGetter(Messages::bedNeeded),
            TextTemplate.CODEC.fieldOf("bed_split").forGetter(Messages::bedSplit)
        ).apply(instance, Messages::new));
    }
}
