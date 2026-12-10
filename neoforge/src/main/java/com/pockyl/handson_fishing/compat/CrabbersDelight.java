package com.pockyl.handson_fishing.compat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.crabbers.CrabbersBridge;
import com.pockyl.handson_fishing.tackle.TackleEntity;

import java.util.List;
import java.util.function.Supplier;

/**
 * Crabber's Delight, optional: its tackle box works with our rod as with any other. The box the angler holds, has in the hotbar
 * or has placed nearby gives its lure, line and bait to the cast: a double lure brings a second catch, a barbed one holds the take
 * open longer, its line casts further, a bait picks the catch from the bait's own table, and the lure, the line and the bait wear
 * as they do there. Its magnetic and storm lures are luck on the player, which our roll reads already; its automatic lure is left
 * out, as every autofishing is on our rod. Its fishing spots give their luck and short wait to our float, and fishing outside one
 * the luck it takes away, by its settings. Answered by {@link CrabbersBridge} when it is installed, with "none" when it is not.
 */
public final class CrabbersDelight {
    public static final String MOD_ID = "crabbersdelight";

    private static volatile boolean broken;

    private CrabbersDelight() {
    }

    public static boolean loaded() {
        return Loaded.VALUE && !broken;
    }

    /** How many times faster the cast flies: its line in the tackle box casts further. */
    public static double castScale(Player angler) {
        return loaded() ? guard(() -> CrabbersBridge.castScale(angler), 1.0D) : 1.0D;
    }

    /** Whether a second catch comes up with every catch: a double lure in the tackle box. */
    public static boolean doubles(Player angler) {
        return loaded() && guard(() -> CrabbersBridge.doubles(angler), false);
    }

    /** The fewest ticks a take stays open: a barbed lure's, else 0. */
    public static int takeAtLeast(@Nullable Player angler) {
        return angler != null && loaded() ? guard(() -> CrabbersBridge.takeAtLeast(angler), 0) : 0;
    }

    /** Luck the place gives the float: a fishing spot's bonus, or the penalty outside one when its settings have it. */
    public static float spotLuck(TackleEntity tackle) {
        return loaded() ? guard(() -> CrabbersBridge.spotLuck(tackle), 0.0F) : 0.0F;
    }

    /** The longest wait for a bite at the float's place: short in a fishing spot, else no limit. */
    public static int waitCap(TackleEntity tackle) {
        return loaded() ? guard(() -> CrabbersBridge.waitCap(tackle), Integer.MAX_VALUE) : Integer.MAX_VALUE;
    }

    /** The float starts its wait: in a fishing spot it twinkles, as a hook does there. */
    public static void waiting(TackleEntity tackle) {
        if (loaded()) {
            guard(() -> {
                CrabbersBridge.waiting(tackle);
                return null;
            }, null);
        }
    }

    /** The catch the bait in the angler's tackle box picks from its own table; null with no such bait (or without the mod). */
    @Nullable
    public static List<ItemStack> baitRoll(TackleEntity tackle, ServerLevel level, Player angler) {
        return loaded() ? guard(() -> CrabbersBridge.baitRoll(tackle, level, angler), null) : null;
    }

    /** A catch landed: the tackle box's lure and line take their wear, its bait is used, and its advancement for bait is earned. */
    public static void landed(Player angler) {
        if (loaded()) {
            guard(() -> {
                CrabbersBridge.landed(angler);
                return null;
            }, null);
        }
    }

    private static <T> T guard(Supplier<T> call, T none) {
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            if (!broken) {
                broken = true;
                HandsOnFishing.LOGGER.warn("Crabber's Delight compatibility is off: this version of Crabber's Delight is not the one it was made for", e);
            }
            return none;
        }
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
