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
    // Whether the last thing a player used on a shulker with their main hand was a dye. It isn't
    // saved, as it only matters to the off hand's use straight after.
    private static final AttachmentType<Boolean> MAIN_HAND_USED_DYE = AttachmentRegistry.create(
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
     * Remembers whether the player's main hand has a dye in it, for {@link #mainHandUsedDye}.
     */
    public static void rememberMainHand(ServerPlayer player) {
        player.setAttached(MAIN_HAND_USED_DYE, isDye(player.getMainHandItem()));
    }

    /**
     * Whether the player's main hand had a dye in it when it was last remembered, even if that dye
     * has been used up since.
     */
    public static boolean mainHandUsedDye(ServerPlayer player) {
        return player.getAttachedOrElse(MAIN_HAND_USED_DYE, false);
    }
}
