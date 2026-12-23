package com.pockyl.handson_fishing.rod;

import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.stardew.StardewTackle;
import com.pockyl.handson_fishing.compat.tide.TideTackle;

/**
 * A float of the mod's own shape, put on the rod's bobber slot as Aquaculture's bobber is. Its colour dyes its painted zone;
 * the rest keeps its own colours.
 */
public final class FloatItem extends DyedTackleItem {
    /** The float any other bobber shows: Aquaculture's classic. */
    public static final String DEFAULT_KIND = "aquaculture";

    private final String kind;

    /** {@code kind}: its models' name, {@code item/rod/float/<kind>}. */
    public FloatItem(Properties properties, String kind, int defaultColor) {
        super(properties, defaultColor);
        this.kind = kind;
    }

    public String kind() {
        return kind;
    }

    /** The float models' name of a bobber stack: ours by kind, Aquaculture's bobber and any other the classic. */
    public static String kindOf(ItemStack bobber) {
        if (bobber.getItem() instanceof FloatItem item) {
            return item.kind;
        }
        String stardew = StardewTackle.floatKind(bobber.getItem());
        if (stardew != null) {
            return stardew;
        }
        String tide = TideTackle.floatKind(bobber.getItem());
        return tide != null ? tide : Starcatcher.floatKind(bobber, DEFAULT_KIND);
    }
}
