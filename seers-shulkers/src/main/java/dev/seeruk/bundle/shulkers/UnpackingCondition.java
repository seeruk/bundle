package dev.seeruk.bundle.shulkers;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.core.HolderGetter;
import org.jspecify.annotations.Nullable;

import static dev.seeruk.bundle.shulkers.SeersShulkers.id;

/**
 * A load condition for data (e.g. recipes) that's met when unpacking is enabled in the config.
 */
public final class UnpackingCondition implements ResourceCondition {
    private final boolean enabled;
    private final ResourceConditionType<UnpackingCondition> type;

    private UnpackingCondition(boolean enabled) {
        this.enabled = enabled;
        this.type = ResourceConditionType.create(id("unpacking_enabled"), MapCodec.unit(this));
    }

    /**
     * Registers the condition, as {@code seers-shulkers:unpacking_enabled}. It can only be
     * registered once.
     */
    public static void register(ShulkersConfig.Unpacking config) {
        ResourceConditions.register(new UnpackingCondition(config.enabled()).type);
    }

    @Override
    public ResourceConditionType<?> getType() {
        return type;
    }

    @Override
    public boolean test(HolderGetter.@Nullable Provider registryInfo) {
        return enabled;
    }
}
