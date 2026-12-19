package dev.seeruk.bundle.resourcezones.scry;

import dev.seeruk.bundle.resourcezones.ResourceZones;
import dev.seeruk.bundle.resourcezones.ResourceZonesConfig;
import dev.seeruk.scry.api.Area;
import dev.seeruk.scry.api.Layer;
import dev.seeruk.scry.api.Rectangle;
import dev.seeruk.scry.api.ScryLayers;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;

import static dev.seeruk.bundle.resourcezones.SeersResourceZones.MOD_ID;

/**
 * Puts resource zones on Scry's maps, through its API, in a layer of their own. Only use it if
 * Scry's API is loaded, as Resource Zones works without it.
 */
public final class ScryZones {
    private static final String LAYER_ID = MOD_ID + ":zones";

    private ScryZones() {}

    /**
     * Sets the layer to every dimension's zones as they are now.
     */
    public static void setLayer(MinecraftServer server, ResourceZonesConfig.Scry config) {
        final var areas = new ArrayList<Area>();
        for (final var dimension : server.levelKeys()) {
            for (final var zone : ZoneShape.of(ResourceZones.chunks(server, dimension))) {
                areas.add(area(dimension, zone, config));
            }
        }
        ScryLayers.set(new Layer(LAYER_ID, config.layer(), areas).withColour(config.colour().getValue()));
    }

    // A zone as an area in a dimension, with its description if it has one
    private static Area area(ResourceKey<Level> dimension, ZoneShape zone, ResourceZonesConfig.Scry config) {
        final var rectangles = zone.rectangles().stream().map(ScryZones::rectangle).toList();
        final var area = new Area(dimension.identifier().toString(), config.name(), rectangles);
        final var description = config.descriptionFor(zone.chunks());
        if (description.isBlank()) {
            return area;
        }
        return area.withDescription(description);
    }

    // The blocks in a rectangle of chunks
    private static Rectangle rectangle(ChunkRectangle chunks) {
        final var northWest = Rectangle.chunk(chunks.west(), chunks.north());
        final var southEast = Rectangle.chunk(chunks.east(), chunks.south());
        return new Rectangle(northWest.west(), northWest.north(), southEast.east(), southEast.south());
    }
}
