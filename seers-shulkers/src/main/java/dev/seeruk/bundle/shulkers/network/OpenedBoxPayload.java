package dev.seeruk.bundle.shulkers.network;

import dev.seeruk.bundle.shulkers.SeersShulkers;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.NonNull;

import java.util.Optional;

/**
 * Network payload that tells a client that a screen is a shulker box that's open as an item, as it
 * looks the same as a placed one otherwise.
 *
 * @param containerId   The ID of the box's menu.
 * @param inventorySlot The box's slot in the player's inventory, if that's where it is.
 */
public record OpenedBoxPayload(int containerId, Optional<Integer> inventorySlot) implements CustomPacketPayload {
    public static final Type<OpenedBoxPayload> TYPE = new Type<>(SeersShulkers.id("opened_box"));

    public static final StreamCodec<ByteBuf, OpenedBoxPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, OpenedBoxPayload::containerId,
        ByteBufCodecs.optional(ByteBufCodecs.VAR_INT), OpenedBoxPayload::inventorySlot,
        OpenedBoxPayload::new
    );

    @Override
    public @NonNull Type<OpenedBoxPayload> type() {
        return TYPE;
    }
}
