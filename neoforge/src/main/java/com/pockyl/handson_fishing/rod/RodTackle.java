package com.pockyl.handson_fishing.rod;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.registry.FishingComponents;

import java.util.ArrayList;
import java.util.List;

/**
 * A rod's four tackle slots: hook, bait, line and bobber, in our component {@code rod_tackle}. A rod built while the mod ran
 * on Aquaculture's rods kept them in Aquaculture's {@code rod_inventory}: with Aquaculture installed that one is read until the
 * first change, which moves the parts into ours. 1.21.11 line: the slots as an object of our own, with the item handler's
 * methods the other lines use.
 */
public final class RodTackle {
    public static final int HOOK = 0;
    public static final int BAIT = 1;
    public static final int LINE = 2;
    public static final int BOBBER = 3;
    public static final int SIZE = 4;
    public static final int SLOTS = SIZE;

    private final ItemStack rod;

    private RodTackle(ItemStack rod) {
        this.rod = rod;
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
    public static RodTackle slots(ItemStack rod) {
        return new RodTackle(rod);
    }

    public static RodTackle of(ItemStack rod) {
        return slots(rod);
    }

    /** One slot's part, empty without one. */
    public static ItemStack get(ItemStack rod, int slot) {
        ItemContainerContents contents = contents(rod);
        if (contents == null) {
            return ItemStack.EMPTY;
        }
        return contents.itemCopies().skip(slot).findFirst().orElse(ItemStack.EMPTY);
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

    public int getSlots() {
        return SIZE;
    }

    public ItemStack getStackInSlot(int slot) {
        return get(rod, slot);
    }

    public void setStackInSlot(int slot, ItemStack stack) {
        if (rod.isEmpty()) {
            return;
        }
        List<ItemStack> slots = new ArrayList<>(SIZE);
        for (int i = 0; i < SIZE; i++) {
            slots.add(i == slot ? stack.copy() : getStackInSlot(i));
        }
        rod.set(FishingComponents.TACKLE.get(), ItemContainerContents.fromItems(slots));
        Aquaculture.dropOldTackle(rod);
    }

    public boolean isItemValid(int slot, ItemStack stack) {
        return Tackle.fits(slot, stack);
    }

    public int getSlotLimit(int slot) {
        return 1;
    }
}
