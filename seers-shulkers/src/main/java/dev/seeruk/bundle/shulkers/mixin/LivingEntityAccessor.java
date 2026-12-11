package dev.seeruk.bundle.shulkers.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Gives access to the flags that say what an entity is doing with an item (e.g. whether it's using
 * one, and with which hand).
 */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("DATA_LIVING_ENTITY_FLAGS")
    static EntityDataAccessor<Byte> getLivingEntityFlags() {
        throw new AssertionError();
    }
}
