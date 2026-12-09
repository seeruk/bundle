package dev.seeruk.bundle.itemtext;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;

/**
 * @param messages   What players are told as they edit their items' text.
 * @param loreDialog The text in the lore dialog.
 */
public record ItemTextConfig(Messages messages, LoreDialogText loreDialog) {
    public static final Codec<ItemTextConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Messages.CODEC.fieldOf("messages").forGetter(ItemTextConfig::messages),
        LoreDialogText.CODEC.fieldOf("lore_dialog").forGetter(ItemTextConfig::loreDialog)
    ).apply(instance, ItemTextConfig::new));

    /**
     * @param spectating Shown when a player can't edit their item, as they're spectating.
     * @param noItem     Shown when a player can't edit their item, as their main hand's empty.
     * @param name       What players are told as they edit an item's name.
     * @param lore       What players are told as they edit an item's lore.
     */
    public record Messages(TextTemplate spectating, TextTemplate noItem, NameMessages name, LoreMessages lore) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("spectating").forGetter(Messages::spectating),
            TextTemplate.CODEC.fieldOf("no_item").forGetter(Messages::noItem),
            NameMessages.CODEC.fieldOf("name").forGetter(Messages::name),
            LoreMessages.CODEC.fieldOf("lore").forGetter(Messages::lore)
        ).apply(instance, Messages::new));
    }

    /**
     * @param updated        Shown when an item's name is set or reset, with {@code ${name}} for
     *                       the name it has now.
     * @param blank          Shown when a new name is blank.
     * @param tooLong        Shown when a new name is too long. {@code ${max_length}} is the most
     *                       characters a name can have, and {@code ${length}} is how many it has.
     * @param tooManyAccents Shown when a new name has too many accents on one character.
     *                       {@code ${max_accents}} is the most one character can have.
     * @param noCustomName   Shown when a name's reset, but the item has no custom name.
     */
    public record NameMessages(
        TextTemplate updated,
        TextTemplate blank,
        TextTemplate tooLong,
        TextTemplate tooManyAccents,
        TextTemplate noCustomName
    ) {
        public static final Codec<NameMessages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("updated").forGetter(NameMessages::updated),
            TextTemplate.CODEC.fieldOf("blank").forGetter(NameMessages::blank),
            TextTemplate.CODEC.fieldOf("too_long").forGetter(NameMessages::tooLong),
            TextTemplate.CODEC.fieldOf("too_many_accents").forGetter(NameMessages::tooManyAccents),
            TextTemplate.CODEC.fieldOf("no_custom_name").forGetter(NameMessages::noCustomName)
        ).apply(instance, NameMessages::new));
    }

    /**
     * @param updated        Shown when an item's lore is edited. {@code ${lore}} is its new lore,
     *                       with each line written with {@code line} (or {@code none} if empty).
     * @param line           A line of lore in {@code updated}. {@code ${number}} is the line's
     *                       number, from 1, and {@code ${line}} is the line itself.
     * @param none           Written in {@code updated} in place of lore, when there's none left.
     * @param tooManyLines   Shown when new lore has too many lines. {@code ${max_lines}} is the
     *                       most lines lore can have, and {@code ${lines}} is how many it has.
     * @param tooManyAccents Shown when new lore has too many accents on one character.
     *                       {@code ${max_accents}} is the most one character can have.
     * @param tooLong        Shown when the lore dialog's text is too long to save.
     *                       {@code ${max_length}} is the most characters it can save at once.
     */
    public record LoreMessages(
        TextTemplate updated,
        TextTemplate line,
        TextTemplate none,
        TextTemplate tooManyLines,
        TextTemplate tooManyAccents,
        TextTemplate tooLong
    ) {
        public static final Codec<LoreMessages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("updated").forGetter(LoreMessages::updated),
            TextTemplate.CODEC.fieldOf("line").forGetter(LoreMessages::line),
            TextTemplate.CODEC.fieldOf("none").forGetter(LoreMessages::none),
            TextTemplate.CODEC.fieldOf("too_many_lines").forGetter(LoreMessages::tooManyLines),
            TextTemplate.CODEC.fieldOf("too_many_accents").forGetter(LoreMessages::tooManyAccents),
            TextTemplate.CODEC.fieldOf("too_long").forGetter(LoreMessages::tooLong)
        ).apply(instance, LoreMessages::new));
    }

    /**
     * @param title        The dialog's title.
     * @param input        The label of the box the lore's written in.
     * @param save         The save button's label.
     * @param hint         Tips on writing lore in the box.
     * @param notAsWritten Shown above the hint when the item's lore wasn't written with Item Text,
     *                     so the box only has its plain text.
     */
    public record LoreDialogText(
        TextTemplate title,
        TextTemplate input,
        TextTemplate save,
        TextTemplate hint,
        TextTemplate notAsWritten
    ) {
        public static final Codec<LoreDialogText> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("title").forGetter(LoreDialogText::title),
            TextTemplate.CODEC.fieldOf("input").forGetter(LoreDialogText::input),
            TextTemplate.CODEC.fieldOf("save").forGetter(LoreDialogText::save),
            TextTemplate.CODEC.fieldOf("hint").forGetter(LoreDialogText::hint),
            TextTemplate.CODEC.fieldOf("not_as_written").forGetter(LoreDialogText::notAsWritten)
        ).apply(instance, LoreDialogText::new));
    }
}
