package com.pockyl.handson_fishing.rod;

import com.teammetallurgy.aquaculture.item.AquaFishingRodItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingComponents;

import java.util.List;

/**
 * What our rod keeps on its stack besides Aquaculture's tackle (hook, bait, line and bobber in its {@code rod_inventory}): the
 * blank's material, the reel and the lure (a spoon), in our components ({@link FishingComponents}). Read without Diegesis, so the item,
 * its model and its casting know them anywhere.
 */
public final class RodData {
    public static final String KEY = HandsOnFishing.MOD_ID;
    private static final String MATERIAL = "Material";
    private static final String REEL = "Reel";
    private static final String LURE = "Lure";
    /** Our reels are named {@code <kind>_reel}; their models {@code item/rod/reel/<kind>}. */
    private static final String REEL_SUFFIX = "_reel";

    private RodData() {
    }

    /** The blank's material; wooden until another was installed. */
    public static RodMaterial material(ItemStack stack) {
        String name = stack.get(FishingComponents.MATERIAL.get());
        RodMaterial material = name == null ? null : RodMaterial.byName(name);
        return material == null ? RodMaterial.WOODEN : material;
    }

    public static void setMaterial(ItemStack stack, RodMaterial material) {
        stack.set(FishingComponents.MATERIAL.get(), material.modelName());
        BlankMaterials.apply(stack, material);
    }

    /** The reel on the rod, empty without one. */
    public static ItemStack reel(ItemStack stack) {
        ItemContainerContents reel = stack.get(FishingComponents.REEL.get());
        return reel == null ? ItemStack.EMPTY : reel.copyOne();
    }

    public static void setReel(ItemStack stack, ItemStack reel) {
        if (reel.isEmpty()) {
            stack.remove(FishingComponents.REEL.get());
            return;
        }
        stack.set(FishingComponents.REEL.get(), ItemContainerContents.fromItems(List.of(reel.copy())));
    }

    /** The kind of reel on the rod, as its models are named ({@code wooden}); null without a reel. Cheap: reads the id only. */
    @Nullable
    public static String reelKind(ItemStack stack) {
        ItemContainerContents reel = stack.get(FishingComponents.REEL.get());
        if (reel == null) {
            return null;
        }
        for (net.minecraft.world.item.ItemStackTemplate on : reel.nonEmptyItems()) {
            String path = BuiltInRegistries.ITEM.getKey(on.item().value()).getPath();
            return path.endsWith(REEL_SUFFIX) ? path.substring(0, path.length() - REEL_SUFFIX.length()) : path;
        }
        return null;
    }

    /** The lure clipped to the line's end in place of the float and the hook (a spoon), empty without one. */
    public static ItemStack lure(ItemStack stack) {
        ItemContainerContents lure = stack.get(FishingComponents.LURE.get());
        return lure == null ? ItemStack.EMPTY : lure.copyOne();
    }

    public static void setLure(ItemStack stack, ItemStack lure) {
        if (lure.isEmpty()) {
            stack.remove(FishingComponents.LURE.get());
            return;
        }
        stack.set(FishingComponents.LURE.get(), ItemContainerContents.fromItems(List.of(lure.copy())));
    }

    /** The lure's component, null without one: for readers that cache by it. */
    @Nullable
    public static ItemContainerContents lureTag(ItemStack stack) {
        return stack.get(FishingComponents.LURE.get());
    }

    /** Whether a lure is on: then the float, the hook and the bait stay in their slots unused. Cheap: reads the component only. */
    public static boolean hasLure(ItemStack stack) {
        return stack.has(FishingComponents.LURE.get());
    }

    public static boolean hasLine(ItemStack stack) {
        return !AquaFishingRodItem.getFishingLine(stack).isEmpty();
    }

    /** What keeps the rod from casting, as the player is told it; null when it can cast. */
    @Nullable
    public static Component missing(ItemStack stack) {
        if (!hasLine(stack)) {
            return Component.translatable("message.handson_fishing.rod.no_line");
        }
        return null;
    }
}
