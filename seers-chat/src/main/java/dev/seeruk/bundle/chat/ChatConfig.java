package dev.seeruk.bundle.chat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * @param tags The wording chat tags are filled in with.
 */
public record ChatConfig(Tags tags) {
    public static final Codec<ChatConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Tags.CODEC.fieldOf("tags").forGetter(ChatConfig::tags)
    ).apply(instance, ChatConfig::new));

    /**
     * @param level       What {@code <level>} becomes. {@code ${level}} is the player's level.
     * @param clickToCopy Shown below the dimension's name when hovering over coordinates.
     * @param dimensions  Dimensions' names.
     */
    public record Tags(TextTemplate level, TextTemplate clickToCopy, List<DimensionName> dimensions) {
        public static final Codec<Tags> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("level").forGetter(Tags::level),
            TextTemplate.CODEC.fieldOf("click_to_copy").forGetter(Tags::clickToCopy),
            DimensionName.CODEC.listOf().fieldOf("dimensions").forGetter(Tags::dimensions)
        ).apply(instance, Tags::new));

        /**
         * The dimension's name, if it's listed.
         */
        public Optional<TextTemplate> dimensionName(ResourceKey<Level> dimension) {
            return dimensions.stream()
                .filter(listed -> listed.id().equals(dimension.identifier()))
                .findFirst()
                .map(DimensionName::name);
        }
    }

    /**
     * @param id   The dimension's ID, e.g. {@code minecraft:the_nether}.
     * @param name The dimension's name.
     */
    public record DimensionName(Identifier id, TextTemplate name) {
        public static final Codec<DimensionName> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.fieldOf("id").forGetter(DimensionName::id),
            TextTemplate.CODEC.fieldOf("name").forGetter(DimensionName::name)
        ).apply(instance, DimensionName::new));
    }
}
