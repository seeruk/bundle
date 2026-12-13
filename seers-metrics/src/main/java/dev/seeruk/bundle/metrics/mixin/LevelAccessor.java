package dev.seeruk.bundle.metrics.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Gives access to a level's ticking block entities, which Vanilla doesn't.
 */
@Mixin(Level.class)
public interface LevelAccessor {
    @Accessor("blockEntityTickers")
    List<TickingBlockEntity> getBlockEntityTickers();
}
