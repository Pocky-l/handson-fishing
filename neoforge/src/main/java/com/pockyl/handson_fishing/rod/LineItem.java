package com.pockyl.handson_fishing.rod;

import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_fishing.look.LineStyle;

/** A line of the mod's own, put on the rod's line slot as Aquaculture's fishing line is, drawn in its own style. */
public final class LineItem extends DyedTackleItem {
    private final LineStyle style;

    public LineItem(Properties properties, LineStyle style, int defaultColor) {
        super(properties, defaultColor);
        this.style = style;
    }

    public LineStyle style() {
        return style;
    }

    /** How a line stack is drawn: ours by its style, Aquaculture's line and any other plain. */
    public static LineStyle styleOf(ItemStack line) {
        return line.getItem() instanceof LineItem item ? item.style : LineStyle.PLAIN;
    }
}
