package com.pockyl.handson_fishing.angler;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.port.StackData;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.FarmersDelight;

import java.util.ArrayList;
import java.util.List;

/**
 * What a fish gives when it is cut with a fillet knife in a crafting grid (Aquaculture's recipe, the fish and a knife). A weighed
 * fish is paid by the size it is drawn at: its kind's fillets times its size to the power 1.5, so a fish twice as long gives about
 * three times as many. One cut gives at most a stack; a bigger fish comes back into the grid as the rest of itself, named "Cut",
 * lighter, until the last cut leaves its bones. A fish without weight keeps Aquaculture's own amount. Farmer's Delight's cutting
 * board pays by the same size ({@link #onBoard}).
 */
public final class Fillets {
    /** The most one cut gives. */
    public static final int PER_CUT = 64;
    /** How the fillets grow with the size the fish is drawn at. */
    private static final double SIZE_POWER = 1.5D;
    /** A neptunium knife's extra, as Aquaculture's. */
    private static final float NEPTUNIUM = 1.25F;
    /** Fish of this many stars or more leave bones; a giant leaves one for every this many times its kind's size. */
    private static final int BONE_STARS = 3;
    private static final float GIANT_BONE_SCALE = 3.0F;
    /** On a cut fish (in our tag): the fillets still in it, all it gave whole, and the weight it had whole. */
    private static final String LEFT = "left";
    private static final String ALL = "all";
    private static final String WHOLE = "whole";
    /** What is being cut on a board of Farmer's Delight's right now. */
    private static final ThreadLocal<ItemStack> CUTTING = ThreadLocal.withInitial(() -> ItemStack.EMPTY);

    private Fillets() {
    }

    /** Whether a fish of this kind is cut into fillets at all: only with Aquaculture, which gives some kinds none (minnows, jellyfish). */
    public static boolean cut(Item kind) {
        return Aquaculture.fillets(kind) > 0;
    }

    /**
     * Every fillet a whole fish of this weight gives, with a plain knife or a neptunium one: rounded by a fraction fixed by the
     * weight, so the crafting grid shows what the cut gives and moving the fish never rolls again; at least one.
     */
    public static int whole(Item kind, double weight, boolean neptunium) {
        int base = Aquaculture.fillets(kind);
        if (base <= 0 || weight <= 0.0D) {
            return 0;
        }
        double fillets = base * Math.pow(Catches.scale(kind, weight), SIZE_POWER) * (neptunium ? NEPTUNIUM : 1.0F);
        int whole = Mth.floor(fillets);
        return Math.max(1, whole + (fraction(weight) < fillets - whole ? 1 : 0));
    }

    /** The fillets still in this fish: the rest of a cut one, all of a whole one; 0 for a fish we do not pay by size. */
    public static int left(ItemStack fish, boolean neptunium) {
        if (Catches.killed(fish)) {
            return cut(fish.getItem()) ? 1 : 0;
        }
        CompoundTag own = StackData.get(fish, HandsOnFishing.MOD_ID);
        if (own != null && own.contains(LEFT)) {
            return own.getInt(LEFT);
        }
        return whole(fish.getItem(), Catches.weight(fish), neptunium);
    }

    /**
     * How many times a kind's own share a weighed fish gives on Farmer's Delight's cutting board: its size to the same power, the
     * rest of a cut one its part of the whole; never less than once, so a small fish still gives what the recipe says. 1 for a fish
     * without weight, one killed by hand and anything that is no fish.
     */
    public static double boardShare(ItemStack fish) {
        double weight = wholeWeight(fish);
        if (weight <= 0.0D || !FishTraits.isFish(fish) || Catches.killed(fish)) {
            return 1.0D;
        }
        CompoundTag own = StackData.get(fish, HandsOnFishing.MOD_ID);
        double part = own != null && own.contains(LEFT) ? own.getInt(LEFT) / (double) Math.max(1, own.getInt(ALL)) : 1.0D;
        return Math.max(1.0D, Math.pow(Catches.scale(fish.getItem(), weight), SIZE_POWER) * part);
    }

    /** What the cutting board gives for this fish: each result as many times as {@link #boardShare} says, in full stacks. */
    public static List<ItemStack> onBoard(ItemStack fish, List<ItemStack> results) {
        double share = boardShare(fish);
        if (share <= 1.0D) {
            return results;
        }
        List<ItemStack> bigger = new ArrayList<>();
        for (ItemStack result : results) {
            double many = result.getCount() * share;
            int left = Mth.floor(many) + (fraction(Catches.weight(fish)) < many - Mth.floor(many) ? 1 : 0);
            while (left > 0) {
                int count = Math.min(left, result.getMaxStackSize());
                bigger.add(result.copyWithCount(count));
                left -= count;
            }
        }
        return bigger;
    }

    /** What lies on the board being cut, empty when none is. */
    public static ItemStack cutting() {
        return CUTTING.get();
    }

    /** A board starts to cut {@code stored}; empty when it is done. */
    public static void cutting(ItemStack stored) {
        CUTTING.set(stored);
    }

    /**
     * What a plain knife makes of a fish in each way of cutting there is, a line for each: the crafting table with Aquaculture, the
     * cutting board with Farmer's Delight. They give different things and numbers, so each line names its place and its item.
     */
    public static List<Component> told(Level level, ItemStack fish) {
        List<Component> lines = new ArrayList<>();
        int fillets = left(fish, false);
        if (fillets > 0) {
            lines.add(told(isCut(fish) ? "fillets_left" : "fillets", fillets, Aquaculture.fillet(1)));
        }
        ItemStack slices = FarmersDelight.cut(level, fish);
        if (!slices.isEmpty()) {
            int count = onBoard(fish, List.of(slices)).stream().mapToInt(ItemStack::getCount).sum();
            lines.add(told("board", count, slices));
        }
        return lines;
    }

    private static Component told(String key, int count, ItemStack given) {
        return Component.translatable("tooltip." + HandsOnFishing.MOD_ID + "." + key, count, given.getHoverName());
    }

    /** Whether this fish was cut already, the rest of it waiting for the knife. */
    public static boolean isCut(ItemStack fish) {
        CompoundTag own = StackData.get(fish, HandsOnFishing.MOD_ID);
        return own != null && own.contains(LEFT);
    }

    /** The cut's fillets for the grid (one fish, one knife), or null to leave it to Aquaculture (a fish without weight). */
    @Nullable
    public static ItemStack assemble(CraftingInput grid) {
        Found found = find(grid);
        if (found == null) {
            return null;
        }
        return Aquaculture.fillet(Math.min(PER_CUT, found.left()));
    }

    /** After a cut: the rest of a big fish goes back into its slot; the last cut of a big one leaves its bones in an empty slot. */
    public static void remaining(CraftingInput grid, NonNullList<ItemStack> rest) {
        Found found = find(grid);
        if (found == null) {
            return;
        }
        int left = found.left() - Math.min(PER_CUT, found.left());
        ItemStack fish = found.fish();
        if (left > 0) {
            rest.set(found.slot(), rest(fish, left, found.left()));
            return;
        }
        int bones = bones(fish);
        for (int slot = 0; bones > 0 && slot < rest.size(); slot++) {
            if (grid.getItem(slot).isEmpty() && rest.get(slot).isEmpty()) {
                rest.set(slot, Aquaculture.fishBones(bones));
                return;
            }
        }
        // 1.21.1: the grid a recipe sees is cut to its items, often with no empty slot. The fish's own slot then: the game puts
        // the bones there once the fish is used up, or hands them to the player.
        if (bones > 0 && rest.get(found.slot()).isEmpty()) {
            rest.set(found.slot(), Aquaculture.fishBones(bones));
        }
    }

    /** The bones a fish leaves: none for small fish, one or two from three stars, more for a giant by its size. */
    public static int bones(ItemStack fish) {
        double weight = wholeWeight(fish);
        if (Catches.giant(fish)) {
            return Math.max(1, Math.round(Catches.scale(fish.getItem(), weight) / GIANT_BONE_SCALE));
        }
        return Catches.stars(fish) >= BONE_STARS ? 1 + (fraction(weight * 3.0D) < 0.5D ? 1 : 0) : 0;
    }

    /**
     * The rest of a fish after a cut: {@code left} fillets still in it out of all it had before this cut ({@code before}, which
     * for a whole fish is all it gives); its weight that share of the whole, its name "Cut" and the fish's.
     */
    private static ItemStack rest(ItemStack fish, int left, int before) {
        ItemStack rest = fish.copyWithCount(1);
        CompoundTag was = StackData.get(rest, HandsOnFishing.MOD_ID);
        if (was == null || !was.contains(LEFT)) {
            StackData.edit(rest, HandsOnFishing.MOD_ID, own -> {
                own.putDouble(WHOLE, Catches.weight(fish));
                own.putInt(ALL, before);
            });
            rest.set(DataComponents.CUSTOM_NAME, Component.translatable("item." + HandsOnFishing.MOD_ID + ".cut_fish", fish.getHoverName())
                    .withStyle(style -> style.withItalic(false)));
        }
        StackData.edit(rest, HandsOnFishing.MOD_ID, own -> own.putInt(LEFT, left));
        CompoundTag own = StackData.get(rest, HandsOnFishing.MOD_ID);
        double weight = own.getDouble(WHOLE) * left / Math.max(left, own.getInt(ALL));
        Catches.setWeight(rest, weight);
        return rest;
    }

    /** The weight the fish had before its first cut. */
    private static double wholeWeight(ItemStack fish) {
        CompoundTag own = StackData.get(fish, HandsOnFishing.MOD_ID);
        return own != null && own.contains(WHOLE) ? own.getDouble(WHOLE) : Catches.weight(fish);
    }

    private record Found(ItemStack fish, int slot, int left, boolean neptunium) {
    }

    /** The weighed fish in the grid and what it still gives, or null when the cut is not ours to pay. */
    @Nullable
    private static Found find(CraftingInput grid) {
        ItemStack fish = ItemStack.EMPTY;
        int slot = -1;
        boolean neptunium = false;
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getItem(i);
            int knife = Aquaculture.knife(stack);
            if (knife >= 0) {
                neptunium = knife > 0;
            } else if (!stack.isEmpty()) {
                fish = stack;
                slot = i;
            }
        }
        if (slot < 0 || Catches.weight(fish) <= 0.0D) {
            return null;
        }
        int left = left(fish, neptunium);
        return left > 0 ? new Found(fish, slot, left, neptunium) : null;
    }

    /** A number in [0, 1) fixed by {@code value}: the same fish always rounds the same way. */
    private static double fraction(double value) {
        long mixed = Double.doubleToLongBits(value) * 0x9E3779B97F4A7C15L;
        return (mixed >>> 11) * 0x1.0p-53;
    }
}
