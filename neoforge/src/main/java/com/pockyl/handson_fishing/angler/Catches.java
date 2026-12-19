package com.pockyl.handson_fishing.angler;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_fishing.port.Clamp;
import com.pockyl.handson_fishing.registry.FishingComponents;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.port.StackData;

import java.util.Locale;

/**
 * What a landed fish carries: its weight (our component, and Aquaculture's too when it is installed: its tooltip and fish mounts read it), and our stars and
 * giant mark. Stars are how rare the fish is for its kind, by its weight against the kind's largest: one for an ordinary fish,
 * four for one near the top, five for a giant (heavier than the kind ever grows). The size it is drawn at in the world follows its
 * weight.
 */
public final class Catches {
    private static final String KEY = HandsOnFishing.MOD_ID;
    private static final String STARS = "stars";
    private static final String GIANT = "giant";
    /** On a fish an angler let go before and caught again: letting it go once more pays nothing. */
    private static final String AGAIN = "again";
    /** On a fish killed any way but the rod: weighed at its kind's smallest, one fillet. */
    private static final String KILLED = "killed";
    /** The largest a giant is drawn: a small fish grown to the longest giant. */
    public static final float GIANT_SCALE_MAX = 32.0F;
    /** How big the lightest fish of a kind is drawn, and the heaviest (its usual size, the middle of its range, is 1). */
    public static final float SMALLEST = 0.6F;
    public static final float LARGEST = 1.8F;
    /** Stars at most: a giant's. */
    public static final int MAX_STARS = 5;

    private Catches() {
    }

    /** The stars of a fish of this share of its kind's largest weight (a giant is over 1). */
    public static int stars(double share, boolean giant) {
        if (giant) {
            return MAX_STARS;
        }
        return share < 0.35D ? 1 : share < 0.6D ? 2 : share < 0.85D ? 3 : 4;
    }

    public static void write(ItemStack fish, double weight, double share, boolean giant) {
        setWeight(fish, weight);
        CompoundTag own = new CompoundTag();
        own.putInt(STARS, stars(share, giant));
        if (giant) {
            own.putBoolean(GIANT, true);
        }
        StackData.editRoot(fish, tag -> tag.put(KEY, own));
    }

    /** Sets the fish's weight, to the hundredth of a pound: ours, and Aquaculture's when it is installed. */
    public static void setWeight(ItemStack fish, double weight) {
        float rounded = (float) (Math.round(weight * 100.0D) / 100.0D);
        fish.set(FishingComponents.FISH_WEIGHT.get(), rounded);
        Aquaculture.setFishWeight(fish, rounded);
    }

    /** Marks a landed fish as one let go before. */
    public static void markAgain(ItemStack fish) {
        StackData.edit(fish, KEY, own -> own.putBoolean(AGAIN, true));
    }

    public static boolean again(ItemStack fish) {
        CompoundTag own = StackData.get(fish, KEY);
        return own != null && own.getBooleanOr(AGAIN, false);
    }

    /**
     * A fish dropped by a fish killed any way but the rod: the smallest of its kind, one star, one fillet. Killed fish stack
     * with each other.
     */
    public static void writeKilled(ItemStack fish) {
        double min = minWeight(fish.getItem());
        double max = maxWeight(fish.getItem());
        write(fish, min, max > 0.0D ? min / max : 0.0D, false);
        StackData.edit(fish, KEY, own -> own.putBoolean(KILLED, true));
    }

    public static boolean killed(ItemStack fish) {
        CompoundTag own = StackData.get(fish, KEY);
        return own != null && own.getBooleanOr(KILLED, false);
    }

    /** A weight as the player reads it: whole pounds from 100 up, else one decimal. */
    public static String pounds(double weight) {
        return String.format(Locale.ROOT, weight >= 100.0D ? "%.0f" : "%.1f", weight);
    }

    /** The fish's weight in pounds; below 0 when it was not weighed. */
    public static double weight(ItemStack fish) {
        Float weight = fish.get(FishingComponents.FISH_WEIGHT.get());
        // A fish weighed by Aquaculture alone, or landed before the mod kept its own: Aquaculture's weight.
        return weight != null ? weight : Aquaculture.fishWeight(fish);
    }

    /**
     * A fish weighed only in Aquaculture's component (landed before the mod kept its own) gets ours too, while Aquaculture is
     * installed: a world that loses Aquaculture later keeps the weight. Aquaculture's stays for its tooltip and mounts.
     */
    public static void moveOldWeight(ItemStack fish) {
        if (fish.isEmpty() || fish.has(FishingComponents.FISH_WEIGHT.get())) {
            return;
        }
        double old = Aquaculture.fishWeight(fish);
        if (old >= 0.0D) {
            fish.set(FishingComponents.FISH_WEIGHT.get(), (float) old);
        }
    }

    /** Its stars, 0 for a fish without ours. */
    public static int stars(ItemStack fish) {
        CompoundTag own = StackData.get(fish, KEY);
        return own == null ? 0 : own.getIntOr(STARS, 0);
    }

    public static boolean giant(ItemStack fish) {
        CompoundTag own = StackData.get(fish, KEY);
        return own != null && own.getBooleanOr(GIANT, false);
    }

    /** The lightest a fish of this kind is ({@link FishTraits}); 0 for what is no fish. */
    public static double minWeight(Item kind) {
        FishTraits.Weights weights = FishTraits.of(kind);
        return weights == null ? 0.0D : weights.min();
    }

    /** The heaviest a fish of this kind grows (a giant goes past it); 0 for what is no fish. */
    public static double maxWeight(Item kind) {
        FishTraits.Weights weights = FishTraits.of(kind);
        return weights == null ? 0.0D : weights.max();
    }

    public static boolean isFish(Item kind) {
        return FishTraits.of(kind) != null;
    }

    /**
     * How big a fish of this weight is drawn against its kind's usual size: by how far up its kind's range it is, so a heavy fish
     * looks heavy at a glance in every kind. The lightest at {@link #SMALLEST}, the middle of the range 1, the heaviest
     * {@link #LARGEST}; a giant goes on along the upper line, many times its kind's size. The one curve of the hook, the line and
     * the item ({@link #weightAt} turns it back).
     */
    public static float scale(Item kind, double weight) {
        double max = maxWeight(kind);
        if (weight <= 0.0D || max <= 0.0D) {
            return 1.0F;
        }
        double min = Math.min(minWeight(kind), max * 0.5D);
        double share = (weight - min) / (max - min);
        double scale = share < 0.5D ? SMALLEST + (1.0D - SMALLEST) * share * 2.0D : 1.0D + (LARGEST - 1.0D) * (share - 0.5D) * 2.0D;
        return Clamp.clamp((float) scale, SMALLEST, GIANT_SCALE_MAX);
    }

    /** The weight a fish of this kind has when it is drawn at {@code scale}: {@link #scale} turned back. */
    public static double weightAt(Item kind, double scale) {
        double max = maxWeight(kind);
        double min = Math.min(minWeight(kind), max * 0.5D);
        double share = scale < 1.0D ? (scale - SMALLEST) / (1.0D - SMALLEST) * 0.5D : 0.5D + (scale - 1.0D) / (LARGEST - 1.0D) * 0.5D;
        return min + Math.max(0.0D, share) * (max - min);
    }

    /** The scale a stack is drawn at: its weight's, 1 for a fish without one. */
    public static float scale(ItemStack fish) {
        double weight = weight(fish);
        return weight <= 0.0D ? 1.0F : scale(fish.getItem(), weight);
    }
}
