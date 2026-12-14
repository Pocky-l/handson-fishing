package com.pockyl.handson_fishing.loot;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.world.entity.npc.villager.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.RetiredRods;

import java.util.ArrayList;
import java.util.List;

/**
 * A trade that would sell a retired rod (the fisherman's enchanted fishing rod, any mod's rod) sells our rod of the same material
 * instead, its enchantments kept, at the same price. Offers already made to a villager stay as they are.
 */
public final class RetiredRodsTrades {
    private RetiredRodsTrades() {
    }

    public static void onVillagerTrades(VillagerTradesEvent event) {
        // Each level gets a wrapped copy of its own: another mod may have left an unmodifiable list in the event.
        Int2ObjectMap<List<VillagerTrades.ItemListing>> trades = event.getTrades();
        for (int level : trades.keySet().toIntArray()) {
            trades.put(level, wrapped(trades.get(level)));
        }
    }

    public static void onWandererTrades(WandererTradesEvent event) {
        wrap(event.getGenericTrades());
        wrap(event.getRareTrades());
    }

    private static List<VillagerTrades.ItemListing> wrapped(List<VillagerTrades.ItemListing> listings) {
        List<VillagerTrades.ItemListing> out = new ArrayList<>(listings.size());
        listings.forEach(listing -> out.add(wrap(listing)));
        return out;
    }

    /** The wanderer's lists cannot be swapped for copies: one another mod made unmodifiable keeps its trades as they are. */
    private static void wrap(List<VillagerTrades.ItemListing> listings) {
        try {
            listings.replaceAll(RetiredRodsTrades::wrap);
        } catch (UnsupportedOperationException e) {
            HandsOnFishing.LOGGER.debug("A wandering trader's trade list is unmodifiable; its rods are left as they are");
        }
    }

    private static VillagerTrades.ItemListing wrap(VillagerTrades.ItemListing listing) {
        return (level, trader, random) -> swap(listing.getOffer(level, trader, random));
    }

    /** The offer with our rod in place of a retired one; the same offer for any other (null stays null). */
    @Nullable
    static MerchantOffer swap(@Nullable MerchantOffer offer) {
        ItemStack rod = offer == null ? null : RetiredRods.replacement(offer.getResult());
        return rod == null ? offer : new MerchantOffer(offer.getItemCostA(), offer.getItemCostB(), rod, offer.getUses(), offer.getMaxUses(),
                offer.getXp(), offer.getPriceMultiplier(), offer.getDemand());
    }
}
