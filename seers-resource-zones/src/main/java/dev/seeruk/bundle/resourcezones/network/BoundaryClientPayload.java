package dev.seeruk.bundle.resourcezones.network;

import dev.seeruk.bundle.resourcezones.SeersResourceZones;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.NonNull;

/**
 * Serverbound payload sent by the optional client part to tell the server whether it's rendering
 * zone boundaries itself, so the server can skip sending redundant particle packets.
 */
public record BoundaryClientPayload(boolean enabled) implements CustomPacketPayload {
    public static final Type<BoundaryClientPayload> TYPE = new Type<>(SeersResourceZones.id("boundary_client"));

    public static final StreamCodec<ByteBuf, BoundaryClientPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, BoundaryClientPayload::enabled,
        BoundaryClientPayload::new
    );

    @Override
    public @NonNull Type<BoundaryClientPayload> type() {
        return TYPE;
    }
}
