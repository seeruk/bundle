package dev.seeruk.bundle.digest.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.seeruk.bundle.digest.shop.TradeEvents;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fires {@link TradeEvents#RESULT} when a trade's result is put in the result slot.
 */
@Mixin(MerchantContainer.class)
abstract class MerchantContainerMixin {
    @Shadow
    @Final
    private Merchant merchant;

    @ModifyExpressionValue(
        method = "updateSellItem",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/item/trading/MerchantOffer;assemble()Lnet/minecraft/world/item/ItemStack;"
        )
    )
    private ItemStack digest$result(ItemStack result) {
        return TradeEvents.RESULT.invoker().modify(merchant, result);
    }
}
