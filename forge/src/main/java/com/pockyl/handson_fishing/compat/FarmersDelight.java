package com.pockyl.handson_fishing.compat;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;

import com.pockyl.handson_fishing.compat.farmersdelight.BoardBridge;

/**
 * Farmer's Delight, optional: what its cutting board makes of a fish, so a fish's tooltip can say it. That a weighed fish is paid by
 * its size there is done by the mixins into its board. Answered by {@link BoardBridge} when it is installed.
 */
public final class FarmersDelight {
    public static final String MOD_ID = "farmersdelight";
    private static final PartGuard GUARD = new PartGuard(MOD_ID, "Farmer's Delight");

    private FarmersDelight() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /**
     * What a plain knife on the board cuts one fish of this kind into by the recipe, whatever its size: the first result that always
     * comes. Empty for a kind the board does not cut and without Farmer's Delight.
     */
    public static ItemStack cut(Level level, ItemStack fish) {
        return loaded() ? GUARD.ask("the cutting board in a fish's tooltip", () -> BoardBridge.cut(level, fish), ItemStack.EMPTY)
                : ItemStack.EMPTY;
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
