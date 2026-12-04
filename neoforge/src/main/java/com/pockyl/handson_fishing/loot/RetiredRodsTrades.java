package com.pockyl.handson_fishing.loot;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.rod.RetiredRods;

/**
 * A trade that would sell a retired rod (the fisherman's enchanted fishing rod, any mod's rod) sells our rod of the same material
 * instead, its enchantments kept, at the same price. Trades are data here, so the swap is made as each offer is drawn
 * ({@code mixin/VillagerTradeMixin}); offers already made to a villager stay as they are.
 */
public final class RetiredRodsTrades {
    private RetiredRodsTrades() {
    }

    /** The offer with our rod in place of a retired one; the same offer for any other (null stays null). */
    @Nullable
    public static MerchantOffer swap(@Nullable MerchantOffer offer) {
        ItemStack rod = offer == null ? null : RetiredRods.replacement(offer.getResult());
        return rod == null ? offer : new MerchantOffer(offer.getItemCostA(), offer.getItemCostB(), rod, offer.getUses(), offer.getMaxUses(),
                offer.getXp(), offer.getPriceMultiplier(), offer.getDemand());
    }
}
