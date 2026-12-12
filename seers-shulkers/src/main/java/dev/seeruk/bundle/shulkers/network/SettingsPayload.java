package dev.seeruk.bundle.shulkers.network;

import dev.seeruk.bundle.shulkers.SeersShulkers;
import dev.seeruk.bundle.shulkers.ShulkersConfig;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jspecify.annotations.NonNull;

/**
 * Network payload that tells a client which of the server's features are turned on.
 *
 * @param opening Whether shulker boxes can be opened without placing them.
 * @param dyeing  Whether shulkers can be dyed.
 */
public record SettingsPayload(boolean opening, boolean dyeing) implements CustomPacketPayload {
    public static final Type<SettingsPayload> TYPE = new Type<>(SeersShulkers.id("settings"));

    public static final StreamCodec<ByteBuf, SettingsPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, SettingsPayload::opening,
        ByteBufCodecs.BOOL, SettingsPayload::dyeing,
        SettingsPayload::new
    );

    public static SettingsPayload of(ShulkersConfig config) {
        return new SettingsPayload(config.opening().enabled(), config.dyeing().enabled());
    }

    @Override
    public @NonNull Type<SettingsPayload> type() {
        return TYPE;
    }
}
