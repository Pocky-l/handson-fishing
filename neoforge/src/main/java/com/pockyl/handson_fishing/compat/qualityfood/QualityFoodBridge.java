package com.pockyl.handson_fishing.compat.qualityfood;

import de.cadentem.quality_food.util.QualityUtils;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_fishing.compat.QualityFood;

/** Quality Food's own calls, behind {@link QualityFood}: the only class that touches the mod. */
public final class QualityFoodBridge {
    private QualityFoodBridge() {
    }

    public static void apply(ItemStack caught, Player angler) {
        QualityUtils.applyQuality(caught, angler, angler.registryAccess());
    }
}
