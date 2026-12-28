package dev.seeruk.bundle.resourcezones;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;
import dev.seeruk.scry.api.Area;
import dev.seeruk.scry.api.Layer;
import net.minecraft.network.chat.TextColor;

/**
 * @param notice   Shown in the action bar while a player is in a resource zone.
 * @param borders  How resource zone borders are shown.
 * @param messages Replies to the {@code /resourcezones} commands any player can use.
 * @param edit     How editing resource zones looks.
 * @param reset    What players are told when resets affect them.
 * @param export   Where resource zones are exported for MCA Selector.
 * @param scry     How resource zones are shown on Scry's maps.
 */
public record ResourceZonesConfig(
    TextTemplate notice,
    Borders borders,
    Messages messages,
    Edit edit,
    Reset reset,
    Export export,
    Scry scry
) {
    public static final Codec<ResourceZonesConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        TextTemplate.CODEC.fieldOf("notice").forGetter(ResourceZonesConfig::notice),
        Borders.CODEC.fieldOf("borders").forGetter(ResourceZonesConfig::borders),
        Messages.CODEC.fieldOf("messages").forGetter(ResourceZonesConfig::messages),
        Edit.CODEC.fieldOf("edit").forGetter(ResourceZonesConfig::edit),
        Reset.CODEC.fieldOf("reset").forGetter(ResourceZonesConfig::reset),
        Export.CODEC.fieldOf("export").forGetter(ResourceZonesConfig::export),
        Scry.CODEC.fieldOf("scry").forGetter(ResourceZonesConfig::scry)
    ).apply(instance, ResourceZonesConfig::new));

    /**
     * @param colour    The colour for rendered walls and fallback particles.
     * @param particles How fallback particles outline zones for clients without the mod.
     */
    public record Borders(TextColor colour, Particles particles) {
        public static final Codec<Borders> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextColor.CODEC.fieldOf("colour").forGetter(Borders::colour),
            Particles.CODEC.fieldOf("particles").forGetter(Borders::particles)
        ).apply(instance, Borders::new));
    }

    /**
     * @param radiusBlocks How many blocks away from a player, horizontally, particles outline zones.
     */
    public record Particles(int radiusBlocks) {
        public static final Codec<Particles> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(1, 64).fieldOf("radius_blocks").forGetter(Particles::radiusBlocks)
        ).apply(instance, Particles::new));
    }

    /**
     * @param borders Replies to {@code /resourcezones borders}.
     */
    public record Messages(BorderMessages borders) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BorderMessages.CODEC.fieldOf("borders").forGetter(Messages::borders)
        ).apply(instance, Messages::new));
    }

    /**
     * @param status    Shown when a player asks for their border settings, with {@code ${state}}
     *                  ({@code on} or {@code off}), {@code ${intensity}}, and {@code ${style}}.
     * @param turnedOn  Shown when a player turns borders on.
     * @param turnedOff Shown when a player turns borders off.
     * @param particles Replies to {@code /resourcezones borders particles}.
     */
    public record BorderMessages(
        TextTemplate status,
        TextTemplate turnedOn,
        TextTemplate turnedOff,
        ParticleMessages particles
    ) {
        public static final Codec<BorderMessages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("status").forGetter(BorderMessages::status),
            TextTemplate.CODEC.fieldOf("turned_on").forGetter(BorderMessages::turnedOn),
            TextTemplate.CODEC.fieldOf("turned_off").forGetter(BorderMessages::turnedOff),
            ParticleMessages.CODEC.fieldOf("particles").forGetter(BorderMessages::particles)
        ).apply(instance, BorderMessages::new));
    }

    /**
     * @param settings     Shown when a player asks for their particle settings, with their
     *                     {@code ${intensity}} and {@code ${style}} as they're written in commands.
     * @param intensitySet Shown when a player sets their particles' intensity. {@code ${intensity}}
     *                     is the new intensity.
     * @param styleSet     Shown when a player sets their particles' style, with {@code ${style}}.
     */
    public record ParticleMessages(
        TextTemplate settings,
        TextTemplate intensitySet,
        TextTemplate styleSet
    ) {
        public static final Codec<ParticleMessages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("settings").forGetter(ParticleMessages::settings),
            TextTemplate.CODEC.fieldOf("intensity_set").forGetter(ParticleMessages::intensitySet),
            TextTemplate.CODEC.fieldOf("style_set").forGetter(ParticleMessages::styleSet)
        ).apply(instance, ParticleMessages::new));
    }

    /**
     * @param status  Shown in the action bar while a player is editing resource zones.
     * @param markers The markers on chunks while a player is editing resource zones.
     */
    public record Edit(TextTemplate status, Markers markers) {
        public static final Codec<Edit> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("status").forGetter(Edit::status),
            Markers.CODEC.fieldOf("markers").forGetter(Edit::markers)
        ).apply(instance, Edit::new));
    }

    /**
     * @param radiusChunks How many chunks away from a player chunks are marked.
     * @param colours      Each kind of marker's colour.
     */
    public record Markers(int radiusChunks, MarkerColours colours) {
        public static final Codec<Markers> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(1, 16).fieldOf("radius_chunks").forGetter(Markers::radiusChunks),
            MarkerColours.CODEC.fieldOf("colours").forGetter(Markers::colours)
        ).apply(instance, Markers::new));
    }

    /**
     * @param zone    Chunks in a zone, that aren't changed.
     * @param added   Chunks to be added to zones.
     * @param removed Chunks to be removed from zones.
     */
    public record MarkerColours(TextColor zone, TextColor added, TextColor removed) {
        public static final Codec<MarkerColours> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextColor.CODEC.fieldOf("zone").forGetter(MarkerColours::zone),
            TextColor.CODEC.fieldOf("added").forGetter(MarkerColours::added),
            TextColor.CODEC.fieldOf("removed").forGetter(MarkerColours::removed)
        ).apply(instance, MarkerColours::new));
    }

    /**
     * @param movedToRespawnPoint Sent to a player moved to their respawn point, because the chunk
     *                            they rejoined in was reset while they were away.
     * @param movedToSpawn        Sent instead when they're moved to world spawn, because they don't
     *                            have a respawn point, or it's gone.
     */
    public record Reset(TextTemplate movedToRespawnPoint, TextTemplate movedToSpawn) {
        public static final Codec<Reset> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("moved_to_respawn_point").forGetter(Reset::movedToRespawnPoint),
            TextTemplate.CODEC.fieldOf("moved_to_spawn").forGetter(Reset::movedToSpawn)
        ).apply(instance, Reset::new));
    }

    /**
     * @param folder Where each dimension's file is written, relative to the server's folder.
     */
    public record Export(String folder) {
        public static final Codec<Export> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("folder").forGetter(Export::folder)
        ).apply(instance, Export::new));
    }

    /**
     * @param layer       The name of the layer that the zones are in.
     * @param colour      The zones' colour.
     * @param name        Each zone's name.
     * @param description Each zone's description, where {@code ${chunks}} is how many chunks it
     *                    covers, or blank for none.
     */
    public record Scry(String layer, TextColor colour, String name, String description) {
        // Scry's limits are constants, so they're copied in here when it's compiled, and the config
        // can be read without Scry
        public static final Codec<Scry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            scryText(Layer.MAX_NAME_LENGTH).fieldOf("layer").forGetter(Scry::layer),
            TextColor.CODEC.fieldOf("colour").forGetter(Scry::colour),
            scryText(Area.MAX_NAME_LENGTH).fieldOf("name").forGetter(Scry::name),
            Codec.STRING.validate(Scry::checkDescription).fieldOf("description").forGetter(Scry::description)
        ).apply(instance, Scry::new));

        // The placeholder in `description`
        private static final String CHUNKS = "${chunks}";

        /**
         * A zone's description, with how many chunks it covers filled in, which is blank if there's
         * none.
         */
        public String descriptionFor(int chunks) {
            return description.replace(CHUNKS, String.valueOf(chunks));
        }

        // Text that Scry refuses if it's blank, or has more than `most` characters
        private static Codec<String> scryText(int most) {
            return Codec.STRING.validate(text -> {
                if (text.isBlank()) {
                    return DataResult.error(() -> "Can't be blank");
                }
                return checkLength(text, text, most);
            });
        }

        // A description can be blank, but can't be longer than Scry allows, even with the most
        // chunks filled in
        private static DataResult<String> checkDescription(String description) {
            final var longest = description.replace(CHUNKS, String.valueOf(Integer.MAX_VALUE));
            return checkLength(description, longest, Area.MAX_DESCRIPTION_LENGTH);
        }

        // Fails if `filled`, i.e. `text` with its placeholders filled in, has more than `most`
        // characters, counting each Unicode code point as one, as Scry does
        private static DataResult<String> checkLength(String text, String filled, int most) {
            final var length = filled.codePointCount(0, filled.length());
            if (length > most) {
                return DataResult.error(() -> "Can be up to %d characters, but has %d: %s".formatted(
                    most,
                    length,
                    text
                ));
            }
            return DataResult.success(text);
        }
    }
}
