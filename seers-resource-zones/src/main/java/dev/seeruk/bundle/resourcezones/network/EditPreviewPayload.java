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
 * Clientbound payload carrying a player's uncommitted edit preview walls in their current
 * dimension.
 *
 * @param editing       Whether the player currently has an edit active (including paused).
 * @param addedColour   The RGB colour for walls around chunks staged to be added.
 * @param removedColour The RGB colour for walls around chunks staged to be removed.
 * @param added         Merged walls around chunks staged to be added.
 * @param removed       Merged walls around chunks staged to be removed.
 */
public record EditPreviewPayload(
    boolean editing,
    int addedColour,
    int removedColour,
    List<BoundarySegment> added,
    List<BoundarySegment> removed
) implements CustomPacketPayload {
    public static final Type<EditPreviewPayload> TYPE = new Type<>(SeersResourceZones.id("edit_preview"));

    public static final StreamCodec<ByteBuf, EditPreviewPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, EditPreviewPayload::editing,
        ByteBufCodecs.INT, EditPreviewPayload::addedColour,
        ByteBufCodecs.INT, EditPreviewPayload::removedColour,
        BoundarySegment.CODEC.apply(ByteBufCodecs.list()), EditPreviewPayload::added,
        BoundarySegment.CODEC.apply(ByteBufCodecs.list()), EditPreviewPayload::removed,
        EditPreviewPayload::new
    );

    public EditPreviewPayload {
        added = List.copyOf(added);
        removed = List.copyOf(removed);
    }

    @Override
    public @NonNull Type<EditPreviewPayload> type() {
        return TYPE;
    }
}
