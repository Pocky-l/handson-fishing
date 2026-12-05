package com.pockyl.handson_fishing.compat.starcatcher;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps Starcatcher's own list of what an item does to fishing true on our rod. Its list is a heading followed by lines that start
 * with " -". On a hook, bobber or bait of its the whole list goes: our stats for the part are shown instead. On anything else (its
 * hats, charms, potions) only the lines that hold on our rod stay ({@link StarcatcherBridge#appliedLines}: extra fish, golden
 * catches, the hidden catch, the wait, fish easier to reel in and so on); the lines about its minigame's wheel, which is gone with
 * its rods, go, and the heading with them when none is left.
 */
public final class StarcatcherTooltips {
    private static final String ENTRY = " -";

    private StarcatcherTooltips() {
    }

    /** Runs after Starcatcher's own tooltip event (a lower priority). */
    public static void onTooltip(ItemTooltipEvent event) {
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
        if (first <= 1) {
            return;
        }
        if (StarcatcherTackle.isTackle(event.getItemStack().getItem())) {
            // The heading over the list, then the list.
            lines.subList(first - 1, end).clear();
            return;
        }
        List<Boolean> applied;
        try {
            applied = StarcatcherBridge.appliedLines(event.getItemStack(), Minecraft.getInstance().hasShiftDown());
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        if (applied.size() != end - first) {
            // Not the list we know how it is made (a rod in hand lists the angler's own): left as it is.
            return;
        }
        List<Component> kept = new ArrayList<>();
        for (int i = 0; i < applied.size(); i++) {
            if (applied.get(i)) {
                kept.add(lines.get(first + i));
            }
        }
        if (kept.size() == applied.size()) {
            return;
        }
        // With no line left the heading goes too.
        List<Component> list = lines.subList(kept.isEmpty() ? first - 1 : first, end);
        list.clear();
        list.addAll(kept);
    }

    private static boolean isEntry(Component line) {
        return line.getContents() instanceof PlainTextContents.LiteralContents literal && ENTRY.equals(literal.text());
    }
}
