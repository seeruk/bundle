package dev.seeruk.bundle.leashables.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Lets villagers be put on leads, and has them walk at their usual speed while they're on one.
 */
@Mixin(Villager.class)
abstract class VillagerMixin extends AbstractVillager {
    // `Villager` doesn't override any of the methods here, so there's nothing to inject into

    protected VillagerMixin(EntityType<? extends AbstractVillager> type, Level level) {
        super(type, level);
    }

    @Override
    public boolean canBeLeashed() {
        return true;
    }

    // Mobs on leads walk at their full speed. A villager's full speed is much faster than most
    // animals', and villagers usually only walk at half of it.
    @Override
    protected double followLeashSpeed() {
        return Villager.SPEED_MODIFIER;
    }
}
