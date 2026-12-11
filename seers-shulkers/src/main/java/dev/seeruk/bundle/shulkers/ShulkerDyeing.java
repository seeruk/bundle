package dev.seeruk.bundle.shulkers;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/**
 * Dyes shulkers with the dye players use on them, as Vanilla dyes sheep.
 */
public final class ShulkerDyeing {
    // How long a click is remembered for if it's never forgotten, in case a player's client doesn't
    // say when its ticks end. Their off hand would be ignored for good otherwise.
    private static final int MAX_CLICK_TICKS = 40;

    // The server tick that a player's current click used a dye on a shulker with their main hand,
    // if it has. It isn't saved, as clicks are short.
    private static final AttachmentType<Integer> MAIN_HAND_USED_DYE = AttachmentRegistry.create(
        SeersShulkers.id("main_hand_used_dye")
    );

    private ShulkerDyeing() {}

    // Only here to make sure the class (and its attachment) is registered on mod initialization.
    public static void init() {}

    /**
     * Whether the item is a dye that shulkers can be dyed with.
     */
    public static boolean isDye(ItemStack stack) {
        return stack.has(DataComponents.DYE);
    }

    /**
     * Dyes the shulker the dye's colour, which uses up one dye (unless the player's in creative
     * mode), and plays a sound. Does nothing if the shulker's already that colour.
     *
     * @param player  The player using the dye.
     * @param dye     What they're using, which must be a dye (see {@link #isDye}).
     * @param shulker The shulker they're using it on.
     * @return Whether the shulker's colour changed.
     */
    public static boolean dye(ServerPlayer player, ItemStack dye, Shulker shulker) {
        final var colour = dye.get(DataComponents.DYE);
        if (shulker.getVariant().equals(Optional.of(colour))) {
            return false;
        }

        shulker.setComponent(DataComponents.SHULKER_COLOR, colour);
        shulker.level().playSound(null, shulker, SoundEvents.DYE_USE, SoundSource.PLAYERS, 1, 1);
        dye.consume(1, player);
        return true;
    }

    /**
     * Remembers that the player's current click used a dye on a shulker with their main hand.
     */
    public static void rememberMainHandUsedDye(ServerPlayer player) {
        player.setAttached(MAIN_HAND_USED_DYE, player.level().getServer().getTickCount());
    }

    /**
     * Forgets whether the player's click used a dye.
     */
    public static void forgetClick(ServerPlayer player) {
        player.removeAttached(MAIN_HAND_USED_DYE);
    }

    /**
     * Whether the player's current click has used a dye on a shulker with their main hand.
     */
    public static boolean mainHandUsedDye(ServerPlayer player) {
        final var usedAt = player.getAttached(MAIN_HAND_USED_DYE);
        return usedAt != null && player.level().getServer().getTickCount() - usedAt <= MAX_CLICK_TICKS;
    }
}
