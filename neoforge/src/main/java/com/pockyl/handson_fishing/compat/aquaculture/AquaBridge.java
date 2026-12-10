package com.pockyl.handson_fishing.compat.aquaculture;

import com.teammetallurgy.aquaculture.api.AquacultureAPI;
import com.teammetallurgy.aquaculture.api.bait.IBaitItem;
import com.teammetallurgy.aquaculture.api.fishing.Hook;
import com.teammetallurgy.aquaculture.entity.FishMountEntity;
import com.teammetallurgy.aquaculture.entity.ai.goal.FollowTypeSchoolLeaderGoal;
import com.teammetallurgy.aquaculture.init.AquaDataComponents;
import com.teammetallurgy.aquaculture.init.AquaItems;
import com.teammetallurgy.aquaculture.init.AquaSounds;
import com.teammetallurgy.aquaculture.item.HookItem;
import com.teammetallurgy.aquaculture.item.crafting.FishFilletRecipe;
import com.teammetallurgy.aquaculture.misc.AquaConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.rod.Dyes;
import com.pockyl.handson_fishing.rod.HookKind;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The only class that calls Aquaculture: reached through {@link com.pockyl.handson_fishing.compat.Aquaculture} only when it
 * is installed, so none of its classes is ever loaded without it.
 */
public final class AquaBridge {
    /** Aquaculture's hooks as ours, made once each. */
    private static final Map<Hook, HookKind> HOOKS = new ConcurrentHashMap<>();

    private AquaBridge() {
    }

    public static void register(IEventBus modBus) {
    }

    @Nullable
    public static HookKind hook(ItemStack stack) {
        if (!(stack.getItem() instanceof HookItem item)) {
            return null;
        }
        Hook hook = item.getHookType();
        if (hook == null) {
            return null;
        }
        return HOOKS.computeIfAbsent(hook, type -> new HookKind(type.getName(), type.getDoubleCatchChance(), type.getMinCatchable(),
                type.getMaxCatchable(), catchSound(type)));
    }

    /** A hook's sound at the take: its own; a note hook of another mod that sets none (Lava Fishing's obsidian one) Aquaculture's note. */
    @Nullable
    private static SoundEvent catchSound(Hook hook) {
        SoundEvent own = hook.getCatchSound();
        return own == null && hook.getName().endsWith("_note") ? AquaSounds.BOBBER_NOTE.get() : own;
    }

    /** Whether an Aquaculture hook (or an addon's, as Lava Fishing's) fishes lava: its fluids hold lava. */
    public static boolean lavaHook(ItemStack stack) {
        return stack.getItem() instanceof HookItem item && item.getHookType() != null
                && item.getHookType().getFluids().contains(FluidTags.LAVA);
    }

    public static boolean isBait(ItemStack stack) {
        return stack.getItem() instanceof IBaitItem;
    }

    public static int baitLure(ItemStack bait) {
        return bait.getItem() instanceof IBaitItem item ? item.getLureSpeedModifier() : 0;
    }

    public static SoundEvent baitBreakSound() {
        return AquaSounds.BOBBER_BAIT_BREAK.get();
    }

    @Nullable
    public static FishTraits.Weights weights(Item kind) {
        if (!AquacultureAPI.FISH_DATA.hasWeight(kind)) {
            return null;
        }
        return new FishTraits.Weights(AquacultureAPI.FISH_DATA.getMinWeight(kind, 0.1D), AquacultureAPI.FISH_DATA.getMaxWeight(kind, 100.0D));
    }

    public static int fillets(Item kind) {
        return AquacultureAPI.FISH_DATA.getFilletAmount(kind, 0);
    }

    public static boolean randomWeight() {
        return AquaConfig.BASIC_OPTIONS.randomWeight.get();
    }

    public static ItemStack fillet(int count) {
        return new ItemStack(AquaItems.FISH_FILLET.get(), count);
    }

    public static ItemStack fishBones(int count) {
        return new ItemStack(AquaItems.FISH_BONES.get(), count);
    }

    public static int knife(ItemStack stack) {
        if (!stack.is(AquacultureAPI.Tags.KNIFE)) {
            return -1;
        }
        return FishFilletRecipe.isKnifeNeptunium(stack.getItem()) ? 1 : 0;
    }

    public static Tier neptunium() {
        return AquacultureAPI.MATS.NEPTUNIUM;
    }

    public static boolean neptuniumEnabled() {
        return AquaConfig.NEPTUNIUM_OPTIONS.enableNeptuniumItems.get();
    }

    public static boolean isSchoolGoal(Goal goal) {
        return goal instanceof FollowTypeSchoolLeaderGoal;
    }

    @Nullable
    public static ItemStack mountedFish(Entity entity) {
        return entity instanceof FishMountEntity mount ? mount.getDisplayedItem() : null;
    }

    public static ResourceKey<CreativeModeTab> tab() {
        return com.teammetallurgy.aquaculture.Aquaculture.GROUP.getKey();
    }

    public static int tackleColor(Item item) {
        if (item == AquaItems.FISHING_LINE.get()) {
            // Black until dyed, it would read as a dark scratch against water and sky: a pale monofilament instead.
            return DyeRamps.UNDYED_LINE;
        }
        return item == AquaItems.BOBBER.get() ? DyeRamps.AQUACULTURE_BOBBER : -1;
    }

    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, index) -> index > 0 ? -1 : 0xFF000000 | Dyes.color(stack), AquaItems.FISHING_LINE.get());
    }

    @Nullable
    public static ItemContainerContents oldTackle(ItemStack rod) {
        return rod.get(AquaDataComponents.ROD_INVENTORY.get());
    }

    public static void dropOldTackle(ItemStack rod) {
        rod.remove(AquaDataComponents.ROD_INVENTORY.get());
    }

    public static double fishWeight(ItemStack fish) {
        Float weight = fish.get(AquaDataComponents.FISH_WEIGHT.get());
        return weight == null ? -1.0D : weight;
    }

    public static void setRandomWeight(ItemStack fish, float weight, double max) {
        fish.set(AquaDataComponents.FISH_WEIGHT.get(), weight);
        if (weight <= max * 0.1D) {
            fish.set(AquaDataComponents.FISH_SIZE.get(), "juvenile");
        } else if (weight <= max * 0.2D) {
            fish.set(AquaDataComponents.FISH_SIZE.get(), "small");
        } else if (weight >= max * 0.8D && weight < max * 0.9D) {
            fish.set(AquaDataComponents.FISH_SIZE.get(), "large");
        } else if (weight >= max * 0.9D) {
            fish.set(AquaDataComponents.FISH_SIZE.get(), "massive");
        }
    }

    public static void setFishWeight(ItemStack fish, float weight) {
        fish.set(AquaDataComponents.FISH_WEIGHT.get(), weight);
        // Our stars say it: Aquaculture's "Large" and "Massive" in front of the name would say it twice.
        fish.remove(AquaDataComponents.FISH_SIZE.get());
    }
}
