package dev.seeruk.bundle.shulkers.mixin;

import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Gives access to the ender chest block that a player's using, as Vanilla keeps it to itself.
 */
@Mixin(PlayerEnderChestContainer.class)
public interface PlayerEnderChestContainerAccessor {
    @Accessor("activeChest")
    @Nullable EnderChestBlockEntity getActiveChest();
}
