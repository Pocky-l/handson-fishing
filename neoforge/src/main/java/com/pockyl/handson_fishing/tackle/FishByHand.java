package com.pockyl.handson_fishing.tackle;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.angler.Catches;

/**
 * The rod is the one good way to a fish. A fish a tackle leads (coming to the bait, at it, on the hook) cannot be hurt: a hit on a
 * hooked one makes it run, so a fight cannot be skipped and a giant cannot be shot off the line. A fish killed any other way
 * drops the smallest of its kind (one star, one fillet, no bone meal); one an angler let go, or one that swam in for a bait,
 * drops nothing. Fish dart away from a player swimming near them ({@link SwimmerPanicGoal}).
 */
public final class FishByHand {
    private FishByHand() {
    }

    public static void onAttack(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof AbstractFish fish) || fish.level().isClientSide()
                || !LiveFish.held(fish) && !LiveFish.summoned(fish) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        event.setCanceled(true);
        TackleEntity tackle = AnglerLink.leading(fish);
        if (tackle != null && tackle.state() == TackleState.FIGHT && tackle.onLine.fight != null && !tackle.onLine.fight.running()) {
            tackle.onLine.fight.runNow(tackle.randomSource());
        }
    }

    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof AbstractFish fish) || fish.level().isClientSide()) {
            return;
        }
        if (LiveFish.letGoBefore(fish) || LiveFish.summoned(fish)) {
            event.setCanceled(true);
            return;
        }
        event.getDrops().removeIf(drop -> drop.getItem().is(Items.BONE_MEAL));
        if (!Config.trophyWeights()) {
            return;
        }
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (Catches.isFish(stack.getItem()) && Catches.maxWeight(stack.getItem()) > 0.0D) {
                Catches.writeKilled(stack);
                drop.setItem(stack);
            }
        }
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof AbstractFish fish) {
            fish.goalSelector.addGoal(1, new SwimmerPanicGoal(fish));
        }
    }
}
