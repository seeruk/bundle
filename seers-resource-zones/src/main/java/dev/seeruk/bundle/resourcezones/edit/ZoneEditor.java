package dev.seeruk.bundle.resourcezones.edit;

import dev.seeruk.bundle.resourcezones.ResourceZones;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Keeps players' edits to resource zones (see {@link ZoneEdit}), only in memory, until they're
 * committed or discarded, or the player leaves.
 *
 * <p>Edits are kept by UUID, so they survive respawning (which makes a new player).
 */
public final class ZoneEditor {
    // Player -> their edit. Concurrent, as it can be read from many threads.
    private static final Map<UUID, ZoneEdit> EDITS = new ConcurrentHashMap<>();
    private static volatile Consumer<ServerPlayer> changeListener = player -> {};

    private ZoneEditor() {}

    /**
     * Registers a listener called whenever a player's edit starts, changes, or ends.
     */
    public static void setChangeListener(Consumer<ServerPlayer> listener) {
        changeListener = listener;
    }

    public static Optional<ZoneEdit> edit(ServerPlayer player) {
        return Optional.ofNullable(EDITS.get(player.getUUID()));
    }

    public static boolean isEditing(ServerPlayer player) {
        return EDITS.containsKey(player.getUUID());
    }

    /**
     * Starts an edit in the given mode, or switches the player's current edit to it.
     */
    public static ZoneEdit start(ServerPlayer player, EditMode mode) {
        final var startedEdit = new AtomicBoolean();
        final var edit = EDITS.compute(player.getUUID(), (uuid, current) -> {
            if (current == null) {
                startedEdit.set(true);
                return ZoneEdit.start(mode);
            }
            return current.withMode(mode);
        });
        if (startedEdit.get()) {
            changeListener.accept(player);
        }
        return edit;
    }

    /**
     * Pauses the player's edit, if they have one, returning it.
     */
    public static Optional<ZoneEdit> pause(ServerPlayer player) {
        return Optional.ofNullable(
            EDITS.computeIfPresent(player.getUUID(), (uuid, edit) -> edit.withMode(EditMode.PAUSED))
        );
    }

    /**
     * Saves the player's edit to resource zones, one change per dimension, and ends it, returning
     * the edit if they had one.
     */
    public static Optional<ZoneEdit> commit(ServerPlayer player) {
        final var edit = Optional.ofNullable(EDITS.remove(player.getUUID()));
        edit.ifPresent(committed -> {
            committed.pending().keySet().forEach(dimension -> ResourceZones.apply(
                player.level().getServer(),
                dimension,
                committed.added(dimension),
                committed.removed(dimension)
            ));
            changeListener.accept(player);
        });

        return edit;
    }

    /**
     * Ends the player's edit without saving it, returning the edit if they had one.
     */
    public static Optional<ZoneEdit> discard(ServerPlayer player) {
        final var edit = Optional.ofNullable(EDITS.remove(player.getUUID()));
        edit.ifPresent(ignored -> changeListener.accept(player));
        return edit;
    }

    public static void markAll(MinecraftServer server) {
        for (final var player : server.getPlayerList().getPlayers()) {
            mark(player);
        }
    }

    /**
     * Stages adding or removing the given chunks for the player, returning how many chunks changed.
     * If the player isn't editing yet, starts a paused edit (provided something actually changed)
     * so flying around to inspect the staged chunks doesn't mark extra ones; otherwise keeps their
     * current mode.
     */
    public static int stage(
        ServerPlayer player,
        ResourceKey<Level> dimension,
        Collection<ChunkPos> chunks,
        boolean adding
    ) {
        final var saved = ResourceZones.chunks(player.level().getServer(), dimension);
        final var changed = new AtomicInteger();
        EDITS.compute(player.getUUID(), (uuid, current) -> {
            final var base = current != null ? current : ZoneEdit.start(EditMode.PAUSED);
            final var staged = base.stage(dimension, chunks, adding, saved);
            changed.set(staged.changed());
            if (current == null && staged.changed() == 0) {
                return null;
            }
            return staged.edit();
        });

        if (changed.get() > 0) {
            changeListener.accept(player);
        }
        return changed.get();
    }

    /**
     * Marks the chunk the player's in, if they're editing.
     */
    public static void mark(ServerPlayer player) {
        final var level = player.level();
        final var changed = new AtomicBoolean();
        EDITS.computeIfPresent(
            player.getUUID(), (uuid, edit) -> {
                final var updated = edit.mark(
                    level.dimension(),
                    player.chunkPosition(),
                    ResourceZones.chunks(level.getServer(), level.dimension())
                );
                if (updated != edit) {
                    changed.set(true);
                }
                return updated;
            }
        );
        if (changed.get()) {
            changeListener.accept(player);
        }
    }

    /**
     * Throws the player's edit away, e.g. because they're disconnecting.
     */
    public static void forget(ServerPlayer player) {
        EDITS.remove(player.getUUID());
    }

    public static void clear() {
        EDITS.clear();
    }
}
