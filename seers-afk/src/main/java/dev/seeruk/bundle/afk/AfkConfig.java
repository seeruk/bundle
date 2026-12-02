package dev.seeruk.bundle.afk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.SharedConstants;

/**
 * @param timeoutSeconds How long a player can go without doing anything before they're AFK.
 * @param tabListName    How AFK players are shown in the tab list, using {@code ${tab_list_name}}
 *                       for how they'd be shown otherwise.
 * @param messages       What everyone's told when a player goes AFK, or comes back.
 */
public record AfkConfig(int timeoutSeconds, TextTemplate tabListName, Messages messages) {
    // The longest timeout whose `timeoutTicks` still fits in an int
    private static final int MAX_TIMEOUT_SECONDS = Integer.MAX_VALUE / SharedConstants.TICKS_PER_SECOND;

    public static final Codec<AfkConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.intRange(1, MAX_TIMEOUT_SECONDS).fieldOf("timeout_seconds").forGetter(AfkConfig::timeoutSeconds),
        TextTemplate.CODEC.fieldOf("tab_list_name").forGetter(AfkConfig::tabListName),
        Messages.CODEC.fieldOf("messages").forGetter(AfkConfig::messages)
    ).apply(instance, AfkConfig::new));

    public int timeoutTicks() {
        return timeoutSeconds * SharedConstants.TICKS_PER_SECOND;
    }

    /**
     * Each message can use {@code ${display_name}} for the player's display name.
     *
     * @param afk  Shown when a player goes AFK.
     * @param back Shown when a player comes back.
     */
    public record Messages(TextTemplate afk, TextTemplate back) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("afk").forGetter(Messages::afk),
            TextTemplate.CODEC.fieldOf("back").forGetter(Messages::back)
        ).apply(instance, Messages::new));
    }
}
