package com.pockyl.handson_fishing.rod;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.LavaFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.tide.TideTackle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aquaculture's four rods and vanilla's: no longer crafted (their recipes are overridden by data), not offered in creative tabs or
 * recipe viewers, and loot that would give one gives our rod of the same material instead. Rods already in a world keep working.
 * Starcatcher's rods too, except that one already in a world is rebuilt as ours ({@code compat/starcatcher/StarcatcherRods}).
 * Tide's thirteen rods as Aquaculture's, each as our blank of the nearest material, and its void hook with them
 * ({@code compat/tide/TideTackle}); one of its rods already in a world (vanilla's too, Tide's own with Tide) is rebuilt as ours
 * ({@code compat/tide/TideRods}). Lava Fishing's two rods as Aquaculture's ({@code compat/LavaFishing}).
 */
public final class RetiredRods {
    private RetiredRods() {
    }

    /** The retired rod items that exist in this game. */
    public static List<ItemStack> stacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (RodMaterial material : RodMaterial.values()) {
            Item item = BuiltInRegistries.ITEM.get(material.item());
            if (item != Items.AIR) {
                stacks.add(new ItemStack(item));
            }
        }
        stacks.addAll(Starcatcher.rods());
        stacks.addAll(LavaFishing.rodStacks());
        List<ResourceLocation> tide = new ArrayList<>(TideTackle.rods().keySet());
        tide.addAll(TideTackle.retiredTackle());
        for (ResourceLocation id : tide) {
            if (BuiltInRegistries.ITEM.containsKey(id)) {
                stacks.add(new ItemStack(BuiltInRegistries.ITEM.get(id)));
            }
        }
        return stacks;
    }

    /** The retired rod items by id, each with the material it shows and is replaced by (they need not exist in this game). */
    public static Map<ResourceLocation, RodMaterial> rods() {
        Map<ResourceLocation, RodMaterial> rods = new LinkedHashMap<>();
        for (RodMaterial material : RodMaterial.values()) {
            rods.put(material.item(), material);
        }
        rods.putAll(TideTackle.rods());
        rods.putAll(LavaFishing.rods());
        return rods;
    }

    /** The material of a retired rod item (vanilla's, Aquaculture's, Tide's, Lava Fishing's); null for any other item. */
    @Nullable
    public static RodMaterial material(Item item) {
        RodMaterial material = RodMaterial.of(item);
        if (material != null) {
            return material;
        }
        RodMaterial tide = TideTackle.rod(item);
        return tide != null ? tide : LavaFishing.rod(item);
    }

    /** Takes them out of every creative tab (vanilla's Tools, Aquaculture's own). */
    public static void hideFromTabs(BuildCreativeModeTabContentsEvent event) {
        for (ItemStack stack : stacks()) {
            event.remove(stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    /**
     * Our rod in place of a retired one: the same material, its enchantments and name, and as worn in share of its uses; null
     * for any other stack.
     */
    @Nullable
    public static ItemStack replacement(ItemStack stack) {
        ItemStack starcatcher = Starcatcher.replacement(stack);
        if (starcatcher != null) {
            return starcatcher;
        }
        RodMaterial material = material(stack.getItem());
        if (material == null) {
            return null;
        }
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        if (material != RodMaterial.WOODEN) {
            RodData.setMaterial(rod, material);
        }
        rod.copyFrom(stack, net.minecraft.core.component.DataComponents.ENCHANTMENTS);
        rod.copyFrom(stack, net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        rod.copyFrom(stack, net.minecraft.core.component.DataComponents.REPAIR_COST);
        if (stack.isDamaged() && stack.getMaxDamage() > 0) {
            float worn = stack.getDamageValue() / (float) stack.getMaxDamage();
            rod.setDamageValue(Math.min(rod.getMaxDamage() - 1, Math.round(worn * rod.getMaxDamage())));
        }
        return rod;
    }
}
