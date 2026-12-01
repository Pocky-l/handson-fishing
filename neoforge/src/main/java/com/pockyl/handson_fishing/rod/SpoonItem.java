package com.pockyl.handson_fishing.rod;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * A spoon: a heavy piece of metal with a hook under it, clipped to the line's end in place of the float and the hook. It casts
 * further, catches only while it is reeled and only predators take it. Its painted back is dyed as the floats are; its front is
 * the bare metal. Never wears, never lost.
 */
public final class SpoonItem extends DyedTackleItem {
    private final String metal;

    /** {@code metal}: its models' name, {@code item/rod/lure/<metal>_spoon}. */
    public SpoonItem(Properties properties, String metal, int defaultColor) {
        super(properties, defaultColor);
        this.metal = metal;
    }

    public String metal() {
        return metal;
    }

    /** The spoon models' name of a lure stack ({@code iron}); null for anything that is no spoon. */
    @Nullable
    public static String metalOf(ItemStack lure) {
        return lure.getItem() instanceof SpoonItem spoon ? spoon.metal : null;
    }
}
