package com.pockyl.handson_fishing.compat;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * What another fishing mod made of a catch landed on our rod.
 *
 * @param counted whether it counted the catch as a fish caught (it gave the statistic itself)
 * @param instead what goes into the angler's hands in the catch's place (a fish caught alive in a bucket); null: the catch as it is
 * @param gone    the catch is no item at all (it came out of the water as a creature): nothing goes into the inventory
 */
public record LandedCatch(boolean counted, @Nullable ItemStack instead, boolean gone) {
    /** Nothing the other mod knows: the catch as it is. */
    public static final LandedCatch NONE = new LandedCatch(false, null, false);
}
