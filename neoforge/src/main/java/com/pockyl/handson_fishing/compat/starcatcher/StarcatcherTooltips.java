package com.pockyl.handson_fishing.compat.starcatcher;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * Takes Starcatcher's own list of what a hook, bobber or bait of its does out of their tooltips: it tells of its minigame, which is
 * gone with its rods; our stats for the part are shown instead. Its list is a heading followed by lines that start with " -".
 */
public final class StarcatcherTooltips {
    private static final String ENTRY = " -";

    private StarcatcherTooltips() {
    }

    /** Runs after Starcatcher's own tooltip event (a lower priority). */
    public static void onTooltip(ItemTooltipEvent event) {
        if (!StarcatcherTackle.isTackle(event.getItemStack().getItem())) {
            return;
        }
        List<Component> lines = event.getToolTip();
        int first = -1;
        int end = -1;
        for (int i = 1; i < lines.size(); i++) {
            if (isEntry(lines.get(i))) {
                if (first < 0) {
                    first = i;
                }
                end = i + 1;
            } else if (first >= 0) {
                break;
            }
        }
        if (first > 1) {
            // The heading over the list, then the list.
            lines.subList(first - 1, end).clear();
        }
    }

    private static boolean isEntry(Component line) {
        return line.getContents() instanceof PlainTextContents.LiteralContents literal && ENTRY.equals(literal.text());
    }
}
