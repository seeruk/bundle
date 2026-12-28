package dev.seeruk.bundle.resourcezones.network;

import dev.seeruk.bundle.resourcezones.SeersResourceZones;
import dev.seeruk.bundle.resourcezones.boundary.BoundarySegment;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * Clientbound payload carrying the merged outer boundary walls of the resource zones in the
 * player's current dimension.
 *
 * @param visible  Whether the player has zone outlines turned on (outside of edit mode).
 * @param colour   The RGB colour for the rendered walls.
 * @param segments The merged boundary wall segments in the player's current dimension.
 */
public record ZonesPayload(boolean visible, int colour, List<BoundarySegment> segments) implements CustomPacketPayload {
    public static final Type<ZonesPayload> TYPE = new Type<>(SeersResourceZones.id("zones"));

    public static final StreamCodec<ByteBuf, ZonesPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, ZonesPayload::visible,
        ByteBufCodecs.INT, ZonesPayload::colour,
        BoundarySegment.CODEC.apply(ByteBufCodecs.list()), ZonesPayload::segments,
        ZonesPayload::new
    );

    public ZonesPayload {
        segments = List.copyOf(segments);
    }

    @Override
    public @NonNull Type<ZonesPayload> type() {
        return TYPE;
    }
}
