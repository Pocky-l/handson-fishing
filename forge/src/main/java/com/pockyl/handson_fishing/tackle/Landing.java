package com.pockyl.handson_fishing.tackle;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.angler.Release;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.FishingUpgrades;
import com.pockyl.handson_fishing.compat.LandedCatch;
import com.pockyl.handson_fishing.compat.LilisLuckyLures;
import com.pockyl.handson_fishing.compat.ProjectMmo;
import com.pockyl.handson_fishing.compat.QualityFood;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.StardewFishing;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.registry.FishingSounds;
import com.pockyl.handson_fishing.rod.CastGuard;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.station.RodSlots;

import java.util.ArrayList;
import java.util.List;

/**
 * The catch, off the hook, into the angler's hands: what a fishing rod's retrieve gives, done here because our tackle is no hook.
 * The items go straight into the inventory (no thrown item flies across), weighed as they were fought; the experience, the
 * fish-caught statistic and the fishing advancements as vanilla gives them (the trigger is fired with a stand-in hook, so
 * datapacks' advancements on fishing work too); Aquaculture's double hook rolls a second catch; the bait is used up; the
 * angler's journal and progress take the fish (and Tide's journal and Starcatcher's guide, with them); a trophy chimes. No fished event is sent: other
 * mods' fishing never sees ours. The few that only pay or season a catch are told of it one by one ({@link ProjectMmo},
 * {@link FishingUpgrades}, {@link QualityFood}). With Starcatcher a catch may be golden, go into the bucket on the hook alive, come
 * with more of its kind (its hats), bring the rod template it guards or come out of the water as a creature ({@link Starcatcher#landed}).
 * With Stardew Fishing a good fish may bring up a treasure chest ({@link StardewFishing#chest}).
 */
final class Landing {
    private Landing() {
    }

    /**
     * Lands the catch, once a tackle: a second call does nothing. The angler may be dead or far off by now ({@link AnglerLink#onTick});
     * everything lands where they are, in their level.
     *
     * @param byHand taken off by a tracked hand, which holds it now and may let it go again ({@link Release#letGo})
     */
    static void land(TackleEntity tackle, Player angler, boolean byHand) {
        if (tackle.landed) {
            return;
        }
        tackle.landed = true;
        Level level = angler.level();
        // What comes out of the water with it comes out there, or at an angler who is in another dimension by now.
        Vec3 at = level == tackle.level() ? tackle.position() : angler.position();
        RandomSource random = tackle.randomSource();
        CastGuard.block(angler);
        tackle.level().broadcastEntityEvent(tackle, TackleEntity.GUARD_EVENT);
        ItemStack rod = AnglerLink.castRod(tackle, angler);
        if (rod.isEmpty()) {
            // Put away while the catch hung, for another rod or none: it is theirs all the same, and that rod's bait it took.
            rod = tackle.onLine.landedWith.isEmpty() ? AnglerLink.rodInHand(angler) : tackle.onLine.landedWith;
        }
        List<ItemStack> caught = new ArrayList<>(tackle.onLine.hooked == null ? List.of() : tackle.onLine.hooked);
        if (!caught.isEmpty()) {
            ItemStack first = caught.get(0);
            HookKind hook = CatchRoll.hook(rod);
            // Aquaculture's double hook: a second catch comes up with the first.
            List<ItemStack> second = hook.doubleCatch() > 0.0D && random.nextDouble() <= hook.doubleCatch() ? CatchRoll.rollSecond(tackle)
                    : List.of();
            caught.addAll(second);
            // With Project MMO: its experience and perks, none for a fish let go before; a pack's rule may take the catch away.
            if (!tackle.onLine.again && !ProjectMmo.landed(angler, rod, () -> new ItemFishedEvent(caught, 1, CatchRoll.probe(tackle, angler)))) {
                Release.notInHand(angler);
                tackle.discard();
                return;
            }
            if (tackle.onLine.weighed) {
                CatchWeights.landed(angler, first, new CatchWeights.Weighed(tackle.onLine.weight, tackle.onLine.share,
                        tackle.onLine.share > 1.0D, power(tackle), tackle.onLine.again));
            }
            aquacultureWeight(first);
            if (!second.isEmpty()) {
                second.forEach(Landing::aquacultureWeight);
                level.playSound(null, angler.getX(), angler.getY(), angler.getZ(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL,
                        0.25F, 1.0F + (random.nextFloat() - random.nextFloat()) * 0.4F);
            }
            // Stacks Starcatcher counted as fish caught already: the statistic is not given twice.
            List<ItemStack> counted = new ArrayList<>();
            // The first fish of a weighed fight at the top stars is Starcatcher's perfect catch.
            boolean perfect = tackle.onLine.weighed && Catches.stars(first) >= Catches.MAX_STARS;
            boolean bucketed = false;
            if (angler instanceof ServerPlayer player) {
                CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rod, CatchRoll.probe(tackle), caught);
                // Tide's advancements for a catch out of lava and out of the void.
                Tide.fished(player, tackle.onLine.fromLava, tackle.onLine.fromAir);
                // Tide's journal and Starcatcher's guide count a catch on our rod as one on their own.
                for (int i = 0; i < caught.size(); i++) {
                    ItemStack fish = caught.get(i);
                    Tide.landed(player, fish);
                    StardewFishing.landed(player, fish);
                    LandedCatch landed = Starcatcher.landed(player, rod, fish, at, tackle.onLine.fightTicks(),
                            perfect && fish == first, fish == first);
                    if (landed.counted()) {
                        counted.add(fish);
                    }
                    if (landed.gone()) {
                        // It came out of the water as a creature: nothing to put away.
                        caught.remove(i--);
                    } else if (landed.instead() != null) {
                        // Alive, in the bucket that was on the hook.
                        caught.set(i, landed.instead());
                        bucketed = true;
                    }
                }
            }
            if (FishTraits.isFish(first)) {
                // With Starcatcher's hats: more of the fish come up with it.
                for (int more = Starcatcher.effects(angler, rod).extraFish(perfect); more > 0; more--) {
                    caught.add(new ItemStack(first.getItem()));
                }
            }
            if (angler instanceof ServerPlayer player && FishTraits.isFish(first)) {
                ItemStack template = Starcatcher.template(player, first, perfect);
                if (!template.isEmpty()) {
                    player.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".template",
                            template.getHoverName(), FishGuide.name(first)), false);
                    caught.add(template);
                }
            }
            if (angler instanceof ServerPlayer player) {
                // With Quality Food: each stack's quality, beside its weight.
                caught.forEach(stack -> QualityFood.landed(player, stack));
                if (!tackle.onLine.again) {
                    FishingUpgrades.landed(player);
                }
                treasure(tackle, player, rod, first, caught, counted);
            }
            Release.notInHand(angler);
            ItemEntity lying = give(angler, caught, counted, random);
            if (byHand && angler.isAlive() && angler instanceof ServerPlayer player && caught.contains(first)) {
                Release.inHand(player, first, lying);
            }
            if (bucketed) {
                useBucket(angler, rod);
            }
            useBait(angler, rod, random);
            // With Lili's Lucky Lures: a fish pool, books or debris where the fish was hooked give their own loot.
            if (level == tackle.level()) {
                LilisLuckyLures.landed(tackle.onLine.hookedFrom, angler);
            }
        }
        int power = power(tackle);
        if (power > 0) {
            // The fight's own experience, on top of the catch's.
            level.addFreshEntity(new ExperienceOrb(level, angler.getX(), angler.getY() + 0.5D, angler.getZ() + 0.5D, power));
        }
        if (tackle.onLine.weighed && tackle.onLine.share >= Catch.TROPHY_SHARE) {
            level.playSound(null, angler.getX(), angler.getEyeY(), angler.getZ(), FishingSounds.TROPHY.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        if (!tackle.isRemoved()) {
            tackle.discard();
        }
    }

    /**
     * With Stardew Fishing: one of its treasure chests with a good fish, its loot among {@code caught}. One a landing, by the fish that
     * was fought; none for a fish let go before, which pays nothing twice.
     */
    private static void treasure(TackleEntity tackle, ServerPlayer angler, ItemStack rod, ItemStack fish, List<ItemStack> caught,
                                 List<ItemStack> counted) {
        if (!tackle.onLine.weighed || tackle.onLine.again || !(tackle.level() instanceof ServerLevel water)) {
            return;
        }
        // By the weight itself: with trophy weights off no stars are on the stack.
        int stars = Catches.stars(tackle.onLine.share, tackle.onLine.share > 1.0D);
        StardewFishing.Chest chest = StardewFishing.chest(water, angler, rod, stars, tackle.randomSource());
        if (chest.isEmpty()) {
            return;
        }
        angler.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + (chest.golden() ? ".chest.golden" : ".chest"),
                FishGuide.name(fish)), false);
        SoundEvent sound = StardewFishing.chestSound(chest.golden());
        if (sound != null) {
            angler.level().playSound(null, angler.getX(), angler.getEyeY(), angler.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        caught.addAll(chest.loot());
        // Loot is no fish caught, whatever is in it.
        counted.addAll(chest.loot());
    }

    private static int power(TackleEntity tackle) {
        if (tackle.onLine.fight != null) {
            return tackle.onLine.fight.power();
        }
        List<ItemStack> hooked = tackle.onLine.hooked;
        return hooked == null || hooked.isEmpty() ? 0 : CatchRoll.power(hooked.get(0).getItem(), tackle.onLine.weight);
    }

    /**
     * Into the inventory, or at the feet when it is full or the angler dead (their inventory is lost to them); each with vanilla's
     * experience and the fish-caught statistic (but for those in {@code counted}, which have it already). The first of them where it
     * lies, when it did not go into the inventory; else null.
     */
    @Nullable
    private static ItemEntity give(Player angler, List<ItemStack> caught, List<ItemStack> counted, RandomSource random) {
        Level level = angler.level();
        ItemEntity lying = null;
        for (ItemStack stack : caught) {
            ItemStack item = stack.copy();
            if (item.is(ItemTags.FISHES) && counted.stream().noneMatch(done -> done == stack)) {
                angler.awardStat(Stats.FISH_CAUGHT, 1);
            }
            // Not isAlive(): who leaves the End by its portal is removed here, but their inventory goes on with them.
            if (angler.isDeadOrDying() || !angler.getInventory().add(item)) {
                ItemEntity dropped = angler.drop(item, false);
                if (stack == caught.get(0)) {
                    lying = dropped;
                }
            }
            level.addFreshEntity(new ExperienceOrb(level, angler.getX(), angler.getY() + 0.5D, angler.getZ() + 0.5D, random.nextInt(6) + 1));
        }
        level.playSound(null, angler.getX(), angler.getY(), angler.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.2F,
                (random.nextFloat() - random.nextFloat()) * 1.4F + 2.0F);
        return lying;
    }

    /**
     * A bait is spent on a catch (or taken by a fish that got away), as Aquaculture spends it: a bait that wears (Aquaculture's)
     * takes a point of wear, the rest one of the stack. True when that was the last of it: the hook is bare now.
     */
    static boolean useBait(Player angler, ItemStack rod, RandomSource random) {
        if (angler.getAbilities().instabuild || !(rod.getItem() instanceof RodItem) || RodData.hasLure(rod)) {
            // A spoon takes the fish, not the bait: the bait waits unused on its hook.
            return false;
        }
        ItemStackHandler slots = RodTackle.slots(rod);
        ItemStack bait = slots.getStackInSlot(RodSlots.BAIT);
        if (bait.isEmpty() || Starcatcher.liveBait(bait)) {
            // No fish eats a bucket: it leaves the hook only with a fish in it.
            return false;
        }
        if (bait.getItem().canBeDepleted()) {
            if (bait.hurt(1, random, null)) {
                bait.setDamageValue(0);
                bait.shrink(1);
                SoundEvent broken = Aquaculture.baitBreakSound();
                if (broken != null) {
                    angler.level().playSound(null, angler.getX(), angler.getY(), angler.getZ(), broken, SoundSource.NEUTRAL, 0.7F, 0.2F);
                }
            }
        } else {
            bait.shrink(1);
        }
        slots.setStackInSlot(RodSlots.BAIT, bait);
        return bait.isEmpty();
    }

    /**
     * A hook that called a creature up (Hybrid Aquatic's) is used up, with a snap; what bait is left on it comes back to the angler,
     * as when a hook is taken off in the rod's scene.
     */
    static void useHook(Player angler, ItemStack rod) {
        angler.level().playSound(null, angler.getX(), angler.getY(), angler.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8F, 1.0F);
        if (angler.getAbilities().instabuild || !(rod.getItem() instanceof RodItem)) {
            return;
        }
        ItemStackHandler slots = RodTackle.slots(rod);
        ItemStack bait = slots.getStackInSlot(RodSlots.BAIT);
        slots.setStackInSlot(RodSlots.HOOK, ItemStack.EMPTY);
        if (!bait.isEmpty()) {
            slots.setStackInSlot(RodSlots.BAIT, ItemStack.EMPTY);
            angler.getInventory().placeItemBackInInventory(bait);
        }
    }

    /** The bucket on the hook went home with a fish in it: one less on the rod. */
    private static void useBucket(Player angler, ItemStack rod) {
        if (angler.getAbilities().instabuild || !(rod.getItem() instanceof RodItem)) {
            return;
        }
        ItemStackHandler slots = RodTackle.slots(rod);
        ItemStack bait = slots.getStackInSlot(RodSlots.BAIT);
        if (Starcatcher.liveBait(bait)) {
            bait.shrink(1);
            slots.setStackInSlot(RodSlots.BAIT, bait);
        }
    }

    /**
     * With our trophy weights off, a fish gets Aquaculture's own random weight when its setting asks for one (its weigher listens
     * for fished items, which ours are not): between its kind's lightest and heaviest, sized as Aquaculture sizes them.
     */
    private static void aquacultureWeight(ItemStack fish) {
        if (Config.trophyWeights() || !Aquaculture.randomWeight()) {
            return;
        }
        FishTraits.Weights weights = FishTraits.of(fish.getItem());
        if (weights == null) {
            return;
        }
        double min = weights.min();
        double max = weights.max();
        double weight = min + Math.random() * (max - min);
        CompoundTag tag = fish.getOrCreateTag();
        tag.putDouble("fishWeight", weight);
        if (weight <= max * 0.1D) {
            tag.putString("fishSize", "juvenile");
        } else if (weight <= max * 0.2D) {
            tag.putString("fishSize", "small");
        } else if (weight >= max * 0.8D && weight < max * 0.9D) {
            tag.putString("fishSize", "large");
        } else if (weight >= max * 0.9D) {
            tag.putString("fishSize", "massive");
        }
    }
}
