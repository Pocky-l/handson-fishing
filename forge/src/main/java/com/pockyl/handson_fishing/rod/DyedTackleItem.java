package com.pockyl.handson_fishing.rod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Tackle dyed as leather is (in the crafting grid with any dyes), with a colour of its own before it is dyed, as Aquaculture's
 * line and bobber: what its slots on the rod and its tackle box take ({@code DyeableLeatherItem} and their tag).
 */
public class DyedTackleItem extends Item implements DyeableLeatherItem {
    private final int defaultColor;

    public DyedTackleItem(Properties properties, int defaultColor) {
        super(properties);
        this.defaultColor = defaultColor;
    }

    @Override
    public int getColor(ItemStack stack) {
        CompoundTag display = stack.getTagElement(TAG_DISPLAY);
        return display != null && display.contains(TAG_COLOR, Tag.TAG_ANY_NUMERIC) ? display.getInt(TAG_COLOR) : defaultColor;
    }

    public int defaultColor() {
        return defaultColor;
    }
}
