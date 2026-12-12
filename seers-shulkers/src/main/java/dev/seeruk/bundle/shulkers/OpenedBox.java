package dev.seeruk.bundle.shulkers;

import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * What's in a shulker box that a player has open as an item, without placing it. Every change is
 * written to the box's item straight away, so there's never anything left to save when it's closed.
 */
public final class OpenedBox extends SimpleContainer {
    private final Player player;
    private final Container container;
    private final int slot;
    private final @Nullable EnderChestBlockEntity enderChest;
    private final ItemStack box;
    private ItemContainerContents contents;

    /**
     * @param player     The player who has the box open.
     * @param container  What the box is in (e.g. the player's inventory).
     * @param slot       The box's slot in the container.
     * @param enderChest The ender chest block the box was opened from, or null if there isn't one.
     */
    OpenedBox(Player player, Container container, int slot, @Nullable EnderChestBlockEntity enderChest) {
        super(ShulkerBoxBlockEntity.CONTAINER_SIZE);
        this.player = player;
        this.container = container;
        this.slot = slot;
        this.enderChest = enderChest;
        this.box = container.getItem(slot);
        this.contents = contentsOf(box);
        contents.copyInto(getItems());
    }

    /**
     * Whether this is the box in the given slot of the container.
     */
    boolean isIn(Container container, int slot) {
        return this.container == container && this.slot == slot;
    }

    /**
     * Returns what the box is in (e.g. the player's inventory).
     */
    Container container() {
        return container;
    }

    /**
     * Returns the box's slot in its container.
     */
    int slot() {
        return slot;
    }

    /**
     * Returns what the box's item had in it when it was last read or written.
     */
    ItemContainerContents contents() {
        return contents;
    }

    @Override
    public void setChanged() {
        super.setChanged();

        // Clicks are refused once the box has gone, or something else has changed it, so this
        // shouldn't happen, but writing to it then could duplicate items
        if (!isUnchanged()) {
            return;
        }

        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
        contents = contentsOf(box);
    }

    // Stays open for a dead player until they respawn, as other screens do, so what's on their
    // cursor is dropped then. If it closed sooner, that would go in their inventory, which has
    // already been dropped, and be lost. Vanilla ignores dead players' clicks.
    @Override
    public boolean stillValid(@NonNull Player player) {
        return player.isDeadOrDying() || (isUnchanged() && isInReach(player));
    }

    private boolean isInReach(Player player) {
        return enderChest == null || enderChest.stillValid(player);
    }

    // Whether the box is still in its slot, with nothing but this having changed what's in it. The
    // count matters because dropping an item leaves its stack in the slot, with a count of 0.
    private boolean isUnchanged() {
        return container.getItem(slot) == box && box.getCount() == 1 && contentsOf(box).equals(contents);
    }

    private static ItemContainerContents contentsOf(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    @Override
    public void startOpen(@NonNull ContainerUser user) {
        playSound(SoundEvents.SHULKER_BOX_OPEN);
    }

    @Override
    public void stopOpen(@NonNull ContainerUser user) {
        playSound(SoundEvents.SHULKER_BOX_CLOSE);
    }

    // Sounds the same as a placed shulker box
    private void playSound(SoundEvent sound) {
        final var pitch = player.getRandom().nextFloat() * 0.1f + 0.9f;
        player.level().playSound(null, player.blockPosition(), sound, SoundSource.BLOCKS, 0.5f, pitch);
    }
}
