package com.pockyl.handson_fishing.compat.stardew;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import com.bonker.stardewfishing.SFConfig;
import com.bonker.stardewfishing.common.init.SFComponentTypes;
import com.bonker.stardewfishing.common.items.LegendaryCatch;
import com.bonker.stardewfishing.proxy.ItemUtils;

/** The calls into Stardew Fishing; only {@link com.pockyl.handson_fishing.compat.StardewFishing} makes them, behind its guard. */
public final class StardewBridge {
    private StardewBridge() {
    }

    /** Its setting: the chance of a treasure chest with a catch. */
    public static double chestChance() {
        return SFConfig.getTreasureChestChance();
    }

    /** Its setting: the chance that a chest is a golden one. */
    public static double goldenChance() {
        return SFConfig.getGoldenChestChance();
    }

    /** Its note on a legendary fish, which it writes itself only on a fished event. */
    public static void recordLegendary(Player angler, ItemStack fish) {
        if (ItemUtils.isLegendaryFish(fish)) {
            fish.set(SFComponentTypes.LEGENDARY_CATCH.get(), new LegendaryCatch(angler));
        }
    }
}
