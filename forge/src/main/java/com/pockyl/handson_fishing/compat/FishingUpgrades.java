package com.pockyl.handson_fishing.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

import com.pockyl.handson_fishing.compat.fishingupgrades.FishingUpgradesBridge;

/**
 * Fishing Upgrades, optional: its four rod enchantments (more fish, meat, ores, trash) bring up their extras with a catch on our rod
 * too, by its own chances. They read the rod in the main hand, as with any rod. Answered by {@link FishingUpgradesBridge} when it is
 * installed.
 */
public final class FishingUpgrades {
    public static final String MOD_ID = "fishingupgrades";
    private static final PartGuard GUARD = new PartGuard(MOD_ID, "Fishing Upgrades");

    private FishingUpgrades() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /** A catch is landed, whatever is in it: once a landing. */
    public static void landed(ServerPlayer angler) {
        if (loaded()) {
            GUARD.attempt("its enchantment for fish", () -> FishingUpgradesBridge.fish(angler));
            GUARD.attempt("its enchantment for meat", () -> FishingUpgradesBridge.meat(angler));
            GUARD.attempt("its enchantment for ores", () -> FishingUpgradesBridge.ores(angler));
            GUARD.attempt("its enchantment for trash", () -> FishingUpgradesBridge.trash(angler));
        }
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
