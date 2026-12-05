package com.pockyl.handson_fishing.compat;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * What Tide gives besides fish at one bite on our rod.
 *
 * @param items    a crate, or the loot of one of its special places; empty: nothing of those this time
 * @param fishOnly Tide has its own junk and treasure for this place (underground, the Nether) and none of them came: our roll
 *                 gives a fish, not vanilla's junk or treasure on top of Tide's
 */
public record TideExtras(List<ItemStack> items, boolean fishOnly) {
    public static final TideExtras NONE = new TideExtras(List.of(), false);
}
