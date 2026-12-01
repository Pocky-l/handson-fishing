package com.pockyl.handson_fishing.client.rod;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.tackle.AnglerLink;

/** 1.21.11 line: vanilla's "cast" rule for a rod being drawn (the 1.21.1 line's model wrapper is {@link RodItemModel} here). */
final class RodModel {
    private RodModel() {
    }

    /**
     * Vanilla's "cast" rule: the holder fishes, and this stack is the rod in use (the main hand's first). The stack drawn is the one
     * in the hand, or the same rod a moment old: the first-person hand keeps the stack it had until its next tick, after the
     * server sent the hand anew.
     */
    static boolean isCast(ItemStack stack, @Nullable LivingEntity entity) {
        if (!(entity instanceof Player player) || !AnglerLink.fishing(player)) {
            return false;
        }
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        boolean mainRod = main.getItem() instanceof FishingRodItem;
        if (stack == main || stack == off) {
            return stack == main || !mainRod;
        }
        return sameRod(stack, main) || !mainRod && sameRod(stack, off);
    }

    private static boolean sameRod(ItemStack stack, ItemStack inHand) {
        RodParts parts = RodParts.of(stack);
        return parts != null && parts.equals(RodParts.of(inHand));
    }
}
