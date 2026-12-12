package dev.seeruk.bundle.shulkers.network;

import dev.seeruk.bundle.shulkers.SeersShulkers;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.NonNull;

/**
 * Network payload that asks the server to open a shulker box in the player's inventory. It's for
 * the creative mode inventory, which doesn't tell the server about clicks.
 *
 * @param inventorySlot The box's slot in the player's inventory.
 */
public record OpenBoxPayload(int inventorySlot) implements CustomPacketPayload {
    public static final Type<OpenBoxPayload> TYPE = new Type<>(SeersShulkers.id("open_box"));

    public static final StreamCodec<ByteBuf, OpenBoxPayload> CODEC =
        ByteBufCodecs.VAR_INT.map(OpenBoxPayload::new, OpenBoxPayload::inventorySlot);

    @Override
    public @NonNull Type<OpenBoxPayload> type() {
        return TYPE;
    }
}
