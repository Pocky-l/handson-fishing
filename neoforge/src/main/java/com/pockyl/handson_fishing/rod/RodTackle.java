package com.pockyl.handson_fishing.rod;

import java.util.ArrayList;
import java.util.List;

import com.teammetallurgy.aquaculture.api.AquacultureAPI;
import com.teammetallurgy.aquaculture.api.bait.IBaitItem;
import com.teammetallurgy.aquaculture.init.AquaDataComponents;
import com.teammetallurgy.aquaculture.item.HookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 1.21.11 line: a rod's four tackle slots (hook, bait, line, bobber) as the other lines' Aquaculture item handler offered them.
 * Aquaculture 2.8 keeps them only in its {@code rod_inventory} component ({@code AquaFishingRodItem.getHandler} reads it); this
 * writes the component back on every change and checks a part as its handler of 2.7 did.
 */
public final class RodTackle {
    public static final int SLOTS = 4;
    private final ItemStack rod;

    private RodTackle(ItemStack rod) {
        this.rod = rod;
    }

    public static RodTackle of(ItemStack rod) {
        return new RodTackle(rod);
    }

    public int getSlots() {
        return SLOTS;
    }

    public ItemStack getStackInSlot(int slot) {
        ItemContainerContents contents = rod.getOrDefault(AquaDataComponents.ROD_INVENTORY.get(), ItemContainerContents.EMPTY);
        return slot < contents.getSlots() ? contents.getStackInSlot(slot) : ItemStack.EMPTY;
    }

    public void setStackInSlot(int slot, ItemStack stack) {
        if (rod.isEmpty()) {
            return;
        }
        List<ItemStack> slots = new ArrayList<>(SLOTS);
        for (int i = 0; i < SLOTS; i++) {
            slots.add(i == slot ? stack.copy() : getStackInSlot(i));
        }
        rod.set(AquaDataComponents.ROD_INVENTORY.get(), ItemContainerContents.fromItems(slots));
    }

    /** Aquaculture's rule: a hook, a bait, a line of its tag, a bobber of its tag. */
    public boolean isItemValid(int slot, ItemStack stack) {
        return switch (slot) {
            case 0 -> stack.getItem() instanceof HookItem;
            case 1 -> stack.getItem() instanceof IBaitItem;
            case 2 -> stack.is(AquacultureAPI.Tags.FISHING_LINE);
            case 3 -> stack.is(AquacultureAPI.Tags.BOBBER);
            default -> false;
        };
    }

    public int getSlotLimit(int slot) {
        return 1;
    }
}
