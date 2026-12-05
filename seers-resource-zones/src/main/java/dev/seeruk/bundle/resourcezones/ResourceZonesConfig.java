package dev.seeruk.bundle.resourcezones;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.seeruk.bundle.text.TextTemplate;
import net.minecraft.network.chat.TextColor;

/**
 * @param notice    Shown in the action bar while a player is in a resource zone.
 * @param particles How resource zones are outlined with particles.
 * @param messages  Replies to the {@code /resourcezones} commands any player can use.
 * @param edit      How editing resource zones looks.
 * @param reset     What players are told when resets affect them.
 * @param export    Where resource zones are exported for MCA Selector.
 */
public record ResourceZonesConfig(
    TextTemplate notice,
    Particles particles,
    Messages messages,
    Edit edit,
    Reset reset,
    Export export
) {
    public static final Codec<ResourceZonesConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        TextTemplate.CODEC.fieldOf("notice").forGetter(ResourceZonesConfig::notice),
        Particles.CODEC.fieldOf("particles").forGetter(ResourceZonesConfig::particles),
        Messages.CODEC.fieldOf("messages").forGetter(ResourceZonesConfig::messages),
        Edit.CODEC.fieldOf("edit").forGetter(ResourceZonesConfig::edit),
        Reset.CODEC.fieldOf("reset").forGetter(ResourceZonesConfig::reset),
        Export.CODEC.fieldOf("export").forGetter(ResourceZonesConfig::export)
    ).apply(instance, ResourceZonesConfig::new));

    /**
     * @param colour       The particles' colour.
     * @param radiusBlocks How many blocks away from a player, horizontally, zones are outlined.
     */
    public record Particles(TextColor colour, int radiusBlocks) {
        public static final Codec<Particles> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextColor.CODEC.fieldOf("colour").forGetter(Particles::colour),
            Codec.intRange(1, 64).fieldOf("radius_blocks").forGetter(Particles::radiusBlocks)
        ).apply(instance, Particles::new));
    }

    /**
     * @param particles Replies to {@code /resourcezones particles}.
     */
    public record Messages(ParticleMessages particles) {
        public static final Codec<Messages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ParticleMessages.CODEC.fieldOf("particles").forGetter(Messages::particles)
        ).apply(instance, Messages::new));
    }

    /**
     * @param settings     Shown when a player asks for their particle settings, with their
     *                     {@code ${intensity}} and {@code ${style}} as they're written in commands.
     * @param turnedOff    Shown when a player turns particles off.
     * @param intensitySet Shown when a player sets their particles' intensity. {@code ${intensity}}
     *                     is the new intensity.
     * @param styleSet     Shown when a player sets their particles' style, with {@code ${style}}.
     */
    public record ParticleMessages(
        TextTemplate settings,
        TextTemplate turnedOff,
        TextTemplate intensitySet,
        TextTemplate styleSet
    ) {
        public static final Codec<ParticleMessages> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            TextTemplate.CODEC.fieldOf("settings").forGetter(ParticleMessages::settings),
            TextTemplate.CODEC.fieldOf("turned_off").forGetter(ParticleMessages::turnedOff),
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
}
