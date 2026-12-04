package com.pockyl.handson_fishing.rod;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.registry.FishingComponents;

/**
 * A rod's four tackle slots: hook, bait, line and bobber, in our component {@code rod_tackle}. A rod built while the mod ran
 * on Aquaculture's rods kept them in Aquaculture's {@code rod_inventory}: with Aquaculture installed that one is read until the
 * first change, which moves the parts into ours.
 */
public final class RodTackle {
    public static final int HOOK = 0;
    public static final int BAIT = 1;
    public static final int LINE = 2;
    public static final int BOBBER = 3;
    public static final int SIZE = 4;

    private RodTackle() {
    }

    /** The rod's slots as they are stored, null when it has none. */
    @Nullable
    public static ItemContainerContents contents(ItemStack rod) {
        ItemContainerContents own = rod.get(FishingComponents.TACKLE.get());
        return own != null ? own : Aquaculture.oldTackle(rod);
    }

    /**
     * The parts Aquaculture kept on an old rod moved into ours at once, while Aquaculture is installed: a world that loses
     * Aquaculture later keeps them ({@link com.pockyl.handson_fishing.compat.OldAquacultureData}).
     */
    public static void moveOld(ItemStack rod) {
        ItemContainerContents old = Aquaculture.oldTackle(rod);
        if (old == null) {
            return;
        }
        if (!rod.has(FishingComponents.TACKLE.get())) {
            rod.set(FishingComponents.TACKLE.get(), old);
        }
        Aquaculture.dropOldTackle(rod);
    }

    /** The rod's slots; a change is written back at once. */
    public static ItemStackHandler slots(ItemStack rod) {
        return new Slots(rod);
    }

    /** One slot's part, empty without one. */
    public static ItemStack get(ItemStack rod, int slot) {
        ItemContainerContents contents = contents(rod);
        if (contents == null || slot >= contents.getSlots()) {
            return ItemStack.EMPTY;
        }
        return contents.getStackInSlot(slot);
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
            ItemContainerContents contents = contents(rod);
            if (contents != null) {
                for (int i = 0; i < Math.min(SIZE, contents.getSlots()); i++) {
                    stacks.set(i, contents.getStackInSlot(i));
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
            rod.set(FishingComponents.TACKLE.get(), ItemContainerContents.fromItems(stacks));
            Aquaculture.dropOldTackle(rod);
        }
    }
}
