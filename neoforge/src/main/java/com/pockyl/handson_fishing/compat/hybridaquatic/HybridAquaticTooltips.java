package com.pockyl.handson_fishing.compat.hybridaquatic;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Takes Hybrid Aquatic's own words out of its hooks' tooltips: what each does on its rods, and how its rods take it ("Needs to be
 * put in the offhand", with Tide "Apply at an angling table"), neither true on our rod. Our stats and features for the hook show
 * instead. No class of Hybrid Aquatic's is touched: its lines are known by their translation keys.
 */
public final class HybridAquaticTooltips {
    private static final String KEYS = "item." + HybridAquaticTackle.NS + ".";

    private HybridAquaticTooltips() {
    }

    /** Runs after the item's own lines are in (they come before the event). */
    public static void onTooltip(ItemTooltipEvent event) {
        if (HybridAquaticTackle.hook(event.getItemStack().getItem()) == null) {
            return;
        }
        event.getToolTip().removeIf(HybridAquaticTooltips::isTheirs);
    }

    /** A line holding one of its hook descriptions ({@code item.hybrid_aquatic.<hook>.description}, {@code ..hook.description_tide}). */
    private static boolean isTheirs(Component line) {
        if (line.getContents() instanceof TranslatableContents translatable) {
            String key = translatable.getKey();
            if (key.startsWith(KEYS) && key.contains(".description")) {
                return true;
            }
        }
        for (Component sibling : line.getSiblings()) {
            if (isTheirs(sibling)) {
                return true;
            }
        }
        return false;
    }
}
