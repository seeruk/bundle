package dev.seeruk.bundle.resourcezones.edit;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * An immutable, uncommitted edit to resource zones, i.e. the chunks a player has marked to be added
 * to or removed from zones, grouped by dimension.
 *
 * @param mode    What happens to the chunks the player flies over.
 * @param pending Each dimension's changed chunks, each mapped to whether it's added (or removed).
 */
public record ZoneEdit(EditMode mode, Map<ResourceKey<Level>, Map<ChunkPos, Boolean>> pending) {
    public ZoneEdit {
        final var copied = new HashMap<ResourceKey<Level>, Map<ChunkPos, Boolean>>();
        pending.forEach((dimension, changes) -> copied.put(dimension, Map.copyOf(changes)));
        pending = Map.copyOf(copied);
    }

    /**
     * A new edit with no changes yet.
     */
    public static ZoneEdit start(EditMode mode) {
        return new ZoneEdit(mode, Map.of());
    }

    public ZoneEdit withMode(EditMode mode) {
        return new ZoneEdit(mode, pending);
    }

    /**
     * The result of staging chunks on an edit.
     *
     * @param edit    The updated edit (the original instance if nothing changed).
     * @param changed How many chunks changed state in the pending edit.
     */
    public record Staged(ZoneEdit edit, int changed) {}

    /**
     * Marks the chunk as the mode says. Marking a chunk as what it already is (e.g. adding a chunk
     * that's already in a zone) drops any change to it, so flying back over a chunk in the other
     * mode undoes it. While paused, nothing changes.
     *
     * @param dimension The dimension the chunk's in.
     * @param chunk     The chunk to mark.
     * @param saved     The dimension's chunks that are in zones now.
     */
    public ZoneEdit mark(ResourceKey<Level> dimension, ChunkPos chunk, Set<ChunkPos> saved) {
        if (mode == EditMode.PAUSED) {
            return this;
        }

        final var adding = mode == EditMode.ADD;
        if (alreadyMarked(dimension, chunk, saved, adding)) {
            return this;
        }

        final var changes = new HashMap<>(in(dimension));
        applyChange(changes, chunk, adding, saved);
        return withDimension(dimension, changes);
    }

    /**
     * Stages adding or removing all of the given chunks, regardless of mode, copying the pending
     * map once. Each chunk follows the same rule as {@link #mark}: marking a chunk as what it's
     * already saved as drops any pending change to it.
     *
     * @param dimension The dimension the chunks are in.
     * @param chunks    The chunks to stage.
     * @param adding    Whether to stage adding (or removing) the chunks.
     * @param saved     The dimension's chunks that are in zones now.
     */
    public Staged stage(ResourceKey<Level> dimension, Collection<ChunkPos> chunks, boolean adding, Set<ChunkPos> saved) {
        if (chunks.isEmpty()) {
            return new Staged(this, 0);
        }

        final var changes = new HashMap<>(in(dimension));
        var changed = 0;
        for (final var chunk : chunks) {
            if (applyChange(changes, chunk, adding, saved)) {
                changed++;
            }
        }

        if (changed == 0) {
            return new Staged(this, 0);
        }
        return new Staged(withDimension(dimension, changes), changed);
    }

    // Applies the change to a single chunk in `changes`, returning whether `changes` was modified
    private static boolean applyChange(
        Map<ChunkPos, Boolean> changes,
        ChunkPos chunk,
        boolean adding,
        Set<ChunkPos> saved
    ) {
        if (saved.contains(chunk) == adding) {
            return changes.remove(chunk) != null;
        }

        final var current = changes.get(chunk);
        if (current != null && current == adding) {
            return false;
        }

        changes.put(chunk, adding);
        return true;
    }

    private ZoneEdit withDimension(ResourceKey<Level> dimension, Map<ChunkPos, Boolean> changes) {
        final var updated = new HashMap<>(pending);
        if (changes.isEmpty()) {
            updated.remove(dimension);
        } else {
            updated.put(dimension, changes);
        }

        return new ZoneEdit(mode, updated);
    }

    // Whether marking the chunk would change nothing: it's saved as the mode would mark it, with
    // no change to it, or it's already changed as the mode would mark it
    private boolean alreadyMarked(ResourceKey<Level> dimension, ChunkPos chunk, Set<ChunkPos> saved, boolean adding) {
        final var change = in(dimension).get(chunk);
        if (saved.contains(chunk) == adding) {
            return change == null;
        }
        return change != null && change == adding;
    }

    /**
     * The dimension's changed chunks, each mapped to whether it's added (or removed).
     */
    public Map<ChunkPos, Boolean> in(ResourceKey<Level> dimension) {
        return pending.getOrDefault(dimension, Map.of());
    }

    public Set<ChunkPos> added(ResourceKey<Level> dimension) {
        return matching(dimension, true);
    }

    public Set<ChunkPos> removed(ResourceKey<Level> dimension) {
        return matching(dimension, false);
    }

    /**
     * How many chunks are added, in every dimension.
     */
    public long added() {
        return count(true);
    }

    /**
     * How many chunks are removed, in every dimension.
     */
    public long removed() {
        return count(false);
    }

    private Set<ChunkPos> matching(ResourceKey<Level> dimension, boolean added) {
        return in(dimension).entrySet().stream()
            .filter(change -> change.getValue() == added)
            .map(Map.Entry::getKey)
            .collect(Collectors.toUnmodifiableSet());
    }

    private long count(boolean added) {
        return pending.values().stream()
            .flatMap(changes -> changes.values().stream())
            .filter(change -> change == added)
            .count();
    }
}
