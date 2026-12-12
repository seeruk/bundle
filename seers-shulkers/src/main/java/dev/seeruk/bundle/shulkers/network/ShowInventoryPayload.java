package dev.seeruk.bundle.shulkers.network;

import dev.seeruk.bundle.shulkers.SeersShulkers;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.NonNull;

/**
 * Network payload that tells a client to show the player's inventory, instead of the shulker box
 * they had open. Vanilla has no way to do this, as only clients open the inventory.
 */
public record ShowInventoryPayload() implements CustomPacketPayload {
    public static final Type<ShowInventoryPayload> TYPE = new Type<>(SeersShulkers.id("show_inventory"));

    public static final StreamCodec<ByteBuf, ShowInventoryPayload> CODEC = StreamCodec.unit(new ShowInventoryPayload());

    @Override
    public @NonNull Type<ShowInventoryPayload> type() {
        return TYPE;
    }
}
