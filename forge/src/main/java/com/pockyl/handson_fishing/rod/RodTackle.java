package com.pockyl.handson_fishing.rod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

/**
 * A rod's four tackle slots: hook, bait, line and bobber. Kept in the stack's tag {@code Inventory} as an item handler writes
 * it, the same tag and layout Aquaculture's rods use: a rod built before the mod stopped needing Aquaculture keeps its parts,
 * and the retired Aquaculture rods of old worlds read the same way.
 */
public final class RodTackle {
    public static final String INVENTORY = "Inventory";
    public static final int HOOK = 0;
    public static final int BAIT = 1;
    public static final int LINE = 2;
    public static final int BOBBER = 3;
    public static final int SIZE = 4;

    private RodTackle() {
    }

    /** The rod's slots, read from its tag; a change is written back at once. */
    public static ItemStackHandler slots(ItemStack rod) {
        return new Slots(rod);
    }

    /** One slot's part, empty without one. */
    public static ItemStack get(ItemStack rod, int slot) {
        CompoundTag tag = rod.getTag();
        if (tag == null || !tag.contains(INVENTORY, Tag.TAG_COMPOUND)) {
            return ItemStack.EMPTY;
        }
        return slots(rod).getStackInSlot(slot);
    }

    public static ItemStack line(ItemStack rod) {
        return get(rod, LINE);
    }

    public static ItemStack bobber(ItemStack rod) {
        return get(rod, BOBBER);
    }

    public static ItemStack bait(ItemStack rod) {
        return get(rod, BAIT);
    }

    public static ItemStack hookStack(ItemStack rod) {
        return get(rod, HOOK);
    }

    public static HookKind hook(ItemStack rod) {
        return Tackle.hook(hookStack(rod));
    }

    private static final class Slots extends ItemStackHandler {
        private final ItemStack rod;

        Slots(ItemStack rod) {
            super(SIZE);
            this.rod = rod;
            CompoundTag tag = rod.getTag();
            if (tag != null && tag.contains(INVENTORY, Tag.TAG_COMPOUND)) {
                deserializeNBT(tag.getCompound(INVENTORY));
                if (getSlots() < SIZE) {
                    // A tag cut short: keep what it has, in four slots.
                    var kept = stacks;
                    setSize(SIZE);
                    for (int i = 0; i < kept.size(); i++) {
                        stacks.set(i, kept.get(i));
                    }
                }
            }
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return Tackle.fits(slot, stack);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            rod.getOrCreateTag().put(INVENTORY, serializeNBT());
        }
    }
}
