package com.pockyl.handson_fishing.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import com.pockyl.handson_fishing.compat.qualityfood.QualityFoodBridge;

/**
 * Quality Food, optional: a catch on our rod gets its quality by its own chances and the angler's luck, as one on any rod does. It
 * waits for the game's word that something was fished, which our rod never gives, so it is asked directly. Answered by
 * {@link QualityFoodBridge} when it is installed.
 */
public final class QualityFood {
    public static final String MOD_ID = "quality_food";
    private static final PartGuard GUARD = new PartGuard(MOD_ID, "Quality Food");

    private QualityFood() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /** Rolls the quality of a stack landed by {@code angler}; what is no food, or has a quality, stays as it is. */
    public static void landed(ServerPlayer angler, ItemStack caught) {
        if (loaded()) {
            GUARD.attempt("the quality of a catch", () -> QualityFoodBridge.apply(caught, angler));
        }
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
