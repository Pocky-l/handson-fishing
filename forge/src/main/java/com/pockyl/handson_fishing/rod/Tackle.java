package com.pockyl.handson_fishing.rod;

import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.hybridaquatic.HybridAquaticTackle;
import com.pockyl.handson_fishing.compat.tide.TideTackle;

/**
 * What goes on the rod's four tackle slots ({@link RodTackle}): our hooks and Aquaculture's, the baits of our tag and
 * Aquaculture's, the lines of our tag (string itself is the plain line) and the floats of our tag. Aquaculture's line and
 * bobber join our tags when it is installed.
 */
public final class Tackle {
    public static final TagKey<Item> LINES = ItemTags.create(HandsOnFishing.id("lines"));
    public static final TagKey<Item> FLOATS = ItemTags.create(HandsOnFishing.id("floats"));
    public static final TagKey<Item> BAITS = ItemTags.create(HandsOnFishing.id("baits"));
    /** How much quicker a fish comes to a bait of our tag: as to each of Aquaculture's. */
    private static final int BAIT_LURE = 1;

    private Tackle() {
    }

    /** The hook a stack is, {@link HookKind#NONE} when it is none. */
    public static HookKind hook(ItemStack stack) {
        if (stack.isEmpty()) {
            return HookKind.NONE;
        }
        if (stack.getItem() instanceof HookItem hook) {
            return hook.kind();
        }
        HookKind aquaculture = Aquaculture.hook(stack);
        if (aquaculture != null) {
            return aquaculture;
        }
        HookKind tide = TideTackle.hook(stack.getItem());
        if (tide != null) {
            return tide;
        }
        HookKind hybridAquatic = HybridAquaticTackle.hook(stack.getItem());
        if (hybridAquatic != null) {
            return hybridAquatic;
        }
        HookKind starcatcher = Starcatcher.hook(stack);
        return starcatcher == null ? HookKind.NONE : starcatcher;
    }

    public static boolean isHook(ItemStack stack) {
        return !hook(stack).isNone();
    }

    /**
     * A bait of our tag or of Aquaculture's; with Starcatcher, an empty bucket too, which brings the fish home alive, and a wither
     * skeleton skull, its bait for the Wither.
     */
    public static boolean isBait(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(BAITS) || Aquaculture.isBait(stack) || Starcatcher.liveBait(stack)
                || Starcatcher.summoningBait(stack) || Starcatcher.otherBait(stack));
    }

    /** How much quicker a fish comes to this bait (Aquaculture's own number for its baits). */
    public static int baitLure(ItemStack bait) {
        if (Aquaculture.isBait(bait)) {
            return Aquaculture.baitLure(bait);
        }
        // No fish comes sooner for a bucket.
        return isBait(bait) && !Starcatcher.liveBait(bait) ? BAIT_LURE : 0;
    }

    public static boolean isLine(ItemStack stack) {
        return !stack.isEmpty() && stack.is(LINES);
    }

    public static boolean isBobber(ItemStack stack) {
        return !stack.isEmpty() && stack.is(FLOATS);
    }

    /** Whether {@code stack} is the kind of part {@code slot} takes. */
    public static boolean fits(int slot, ItemStack stack) {
        return switch (slot) {
            case RodTackle.HOOK -> isHook(stack);
            case RodTackle.BAIT -> isBait(stack);
            case RodTackle.LINE -> isLine(stack);
            case RodTackle.BOBBER -> isBobber(stack);
            default -> false;
        };
    }
}
