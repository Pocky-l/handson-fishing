package com.pockyl.handson_fishing.station;

import com.teammetallurgy.aquaculture.item.AquaFishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;

import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.SpoonItem;

/**
 * The rod's own slots as the held scene works them: the reel and the lure (kept by us on the stack) and Aquaculture's four (hook,
 * bait, line, bobber, in its item handler, the same its tackle box fills). What goes on needs what it goes on: a line a reel, a
 * hook or a bobber a line, bait a hook, a lure a line on a reel.
 */
public final class RodSlots {
    /** Aquaculture's slots in its handler. */
    public static final int HOOK = 0;
    public static final int BAIT = 1;
    public static final int LINE = 2;
    public static final int BOBBER = 3;

    private RodSlots() {
    }

    /** The reel seat. */
    public static SlotStorage reel(ItemStack rod) {
        return new SlotStorage() {
            @Override
            public int size() {
                return 1;
            }

            @Override
            public ItemStack get(int index) {
                return RodData.reel(rod);
            }

            @Override
            public void set(int index, ItemStack stack) {
                RodData.setReel(rod, stack);
            }

            @Override
            public boolean mayPlace(int index, ItemStack stack) {
                return stack.is(FishingItems.REELS);
            }

            @Override
            public int limit(int index, ItemStack stack) {
                return 1;
            }
        };
    }

    /**
     * The lure clipped to the line's end (a spoon), kept by us on the stack: it needs a line on a reel (a pole cannot cast it), and
     * while it is on the float, the hook and the bait wait unused in their slots.
     */
    public static SlotStorage lure(ItemStack rod) {
        return new SlotStorage() {
            @Override
            public int size() {
                return 1;
            }

            @Override
            public ItemStack get(int index) {
                return RodData.lure(rod);
            }

            @Override
            public void set(int index, ItemStack stack) {
                RodData.setLure(rod, stack);
            }

            @Override
            public boolean mayPlace(int index, ItemStack stack) {
                return stack.getItem() instanceof SpoonItem && lureCarrierOn(rod);
            }

            @Override
            public int limit(int index, ItemStack stack) {
                return 1;
            }
        };
    }

    /** Whether a lure can go on: a line wound on a reel. */
    public static boolean lureCarrierOn(ItemStack rod) {
        return RodData.reelKind(rod) != null && RodData.hasLine(rod);
    }

    /** Aquaculture's hook, bait, line and bobber slots. */
    public static SlotStorage tackle(ItemStack rod) {
        return new SlotStorage() {
            @Override
            public int size() {
                return 4;
            }

            @Override
            public ItemStack get(int index) {
                return handler().getStackInSlot(index);
            }

            @Override
            public void set(int index, ItemStack stack) {
                handler().setStackInSlot(index, stack);
            }

            @Override
            public boolean mayPlace(int index, ItemStack stack) {
                return handler().isItemValid(index, stack) && carrierOn(rod, index);
            }

            @Override
            public int limit(int index, ItemStack stack) {
                return handler().getSlotLimit(index);
            }

            private ItemStackHandler handler() {
                return AquaFishingRodItem.getHandler(rod);
            }
        };
    }

    /**
     * Whether what a tackle slot's part goes on is there: the line goes on any rod (on the reel, or tied to the tip without one),
     * hook and bobber on the line, bait on the hook; none of the three while a lure takes the line's end.
     */
    public static boolean carrierOn(ItemStack rod, int index) {
        ItemStackHandler tackle = AquaFishingRodItem.getHandler(rod);
        if (index != LINE && RodData.hasLure(rod)) {
            return false;
        }
        return switch (index) {
            case LINE -> true;
            case HOOK, BOBBER -> !tackle.getStackInSlot(LINE).isEmpty();
            case BAIT -> !tackle.getStackInSlot(HOOK).isEmpty();
            default -> false;
        };
    }
}
