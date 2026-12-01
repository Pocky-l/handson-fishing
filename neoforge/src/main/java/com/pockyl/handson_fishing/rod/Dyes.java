package com.pockyl.handson_fishing.rod;

import java.util.List;

import com.teammetallurgy.aquaculture.init.AquaItems;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

import com.pockyl.handson_fishing.look.DyeRamps;

/**
 * 1.21.1 line: dyed tackle. 1.20.1's {@code DyeableLeatherItem} is the tag {@code minecraft:dyeable} and the {@code dyed_color}
 * component here; an item's colour before it is dyed is ours to know (vanilla keeps it in each item's colour handler).
 */
public final class Dyes {
    private Dyes() {
    }

    /** Whether the stack takes dyes as leather does (Aquaculture's line and bobber, our lines, floats and spoons). */
    public static boolean dyeable(ItemStack stack) {
        return !stack.isEmpty() && stack.is(ItemTags.DYEABLE);
    }

    /** The stack's colour as 0xRRGGBB: its dye, or its item's own colour before it is dyed. */
    public static int color(ItemStack stack) {
        return DyedItemColor.getOrDefault(stack, defaultColor(stack.getItem())) & 0xFFFFFF;
    }

    /** An item's colour before it is dyed. */
    public static int defaultColor(Item item) {
        if (item instanceof DyedTackleItem tackle) {
            return tackle.defaultColor();
        }
        if (item == AquaItems.FISHING_LINE.get()) {
            return AquaLineColor.UNDYED;
        }
        if (item == AquaItems.BOBBER.get()) {
            return DyeRamps.AQUACULTURE_BOBBER;
        }
        return DyedItemColor.LEATHER_COLOR;
    }

    /** A copy of the stack dyed with {@code dyes}, as in the crafting grid. */
    public static ItemStack dye(ItemStack stack, List<DyeItem> dyes) {
        return DyedItemColor.applyDyes(stack.copy(), dyes);
    }
}
