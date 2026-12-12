package dev.seeruk.bundle.shulkers.network;

import dev.seeruk.bundle.shulkers.SeersShulkers;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.NonNull;

/**
 * Network payload that asks the server to close an open shulker box, and go back to the screen that
 * the player opened it from.
 */
public record GoBackPayload() implements CustomPacketPayload {
    public static final Type<GoBackPayload> TYPE = new Type<>(SeersShulkers.id("go_back"));

    public static final StreamCodec<ByteBuf, GoBackPayload> CODEC = StreamCodec.unit(new GoBackPayload());

    @Override
    public @NonNull Type<GoBackPayload> type() {
        return TYPE;
    }
}
