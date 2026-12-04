package com.pockyl.handson_fishing.compat.tide;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Takes Tide's own words of what a line, hook or bait of its does out of their tooltips ("-10% fish speed", "When used as bait:
 * +2 fishing speed"): they tell of its minigame and its hook, gone with its rods; our stats and features for the part are shown
 * instead. No Tide class is touched: its lines are known by their translation keys.
 */
public final class TideTooltips {
    private TideTooltips() {
    }

    /** Runs after Tide's own tooltip event (a lower priority). */
    public static void onTooltip(ItemTooltipEvent event) {
        Item item = event.getItemStack().getItem();
        if (TideTackle.hook(item) == null && TideTackle.line(item) == null && TideTackle.bait(item) == null) {
            return;
        }
        event.getToolTip().removeIf(TideTooltips::isTides);
    }

    /** A line holding one of Tide's tackle descriptions or bait effects, anywhere in it. */
    private static boolean isTides(Component line) {
        if (line.getContents() instanceof TranslatableContents translatable) {
            String key = translatable.getKey();
            if (key.startsWith("text.tide.bait_tooltip.") || key.startsWith("item.tide.") && key.contains(".desc")) {
                return true;
            }
        }
        for (Component sibling : line.getSiblings()) {
            if (isTides(sibling)) {
                return true;
            }
        }
        return false;
    }
}
