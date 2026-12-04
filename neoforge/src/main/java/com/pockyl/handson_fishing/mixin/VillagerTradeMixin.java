package com.pockyl.handson_fishing.mixin;

import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_fishing.loot.RetiredRodsTrades;

/**
 * Every offer a villager or the wandering trader draws from a trade: one that sells a retired rod sells our rod instead
 * ({@link RetiredRodsTrades}), whichever data pack wrote the trade.
 */
@Mixin(VillagerTrade.class)
public abstract class VillagerTradeMixin {
    @Inject(method = "getOffer", at = @At("RETURN"), cancellable = true)
    private void handson_fishing$ourRod(LootContext context, CallbackInfoReturnable<MerchantOffer> info) {
        MerchantOffer offer = info.getReturnValue();
        MerchantOffer swapped = RetiredRodsTrades.swap(offer);
        if (swapped != offer) {
            info.setReturnValue(swapped);
        }
    }
}
