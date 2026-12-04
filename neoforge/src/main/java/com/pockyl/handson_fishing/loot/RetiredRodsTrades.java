package com.pockyl.handson_fishing.loot;

import net.minecraft.world.entity.npc.villager.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.rod.RetiredRods;

import java.util.List;

/**
 * A trade that would sell a retired rod (the fisherman's enchanted fishing rod, any mod's rod) sells our rod of the same material
 * instead, its enchantments kept, at the same price. Offers already made to a villager stay as they are.
 */
public final class RetiredRodsTrades {
    private RetiredRodsTrades() {
    }

    public static void onVillagerTrades(VillagerTradesEvent event) {
        event.getTrades().values().forEach(RetiredRodsTrades::wrap);
    }

    public static void onWandererTrades(WandererTradesEvent event) {
        wrap(event.getGenericTrades());
        wrap(event.getRareTrades());
    }

    private static void wrap(List<VillagerTrades.ItemListing> listings) {
        listings.replaceAll(listing -> (level, trader, random) -> swap(listing.getOffer(level, trader, random)));
    }

    /** The offer with our rod in place of a retired one; the same offer for any other (null stays null). */
    @Nullable
    static MerchantOffer swap(@Nullable MerchantOffer offer) {
        ItemStack rod = offer == null ? null : RetiredRods.replacement(offer.getResult());
        return rod == null ? offer : new MerchantOffer(offer.getItemCostA(), offer.getItemCostB(), rod, offer.getUses(), offer.getMaxUses(),
                offer.getXp(), offer.getPriceMultiplier(), offer.getDemand());
    }
}
