package com.pockyl.handson_fishing.rod;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;

import java.util.ArrayList;
import java.util.List;

/**
 * Aquaculture's four rods and vanilla's: no longer crafted (their recipes are overridden by data), not offered in creative tabs or
 * recipe viewers, and loot that would give one gives our rod of the same material instead. Rods already in a world keep working.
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
        return stacks;
    }

    /** Takes them out of every creative tab (vanilla's Tools, Aquaculture's own). */
    public static void hideFromTabs(BuildCreativeModeTabContentsEvent event) {
        for (ItemStack stack : stacks()) {
            event.getEntries().remove(stack);
        }
    }

    /**
     * Our rod in place of a retired one: the same material, its enchantments and name, and as worn in share of its uses; null
     * for any other stack.
     */
    @Nullable
    public static ItemStack replacement(ItemStack stack) {
        RodMaterial material = RodMaterial.of(stack.getItem());
        if (material == null) {
            return null;
        }
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        if (material != RodMaterial.WOODEN) {
            RodData.setMaterial(rod, material);
        }
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            for (String key : List.of("Enchantments", "display", "RepairCost")) {
                if (tag.contains(key)) {
                    rod.getOrCreateTag().put(key, tag.get(key).copy());
                }
            }
        }
        if (stack.isDamaged() && stack.getMaxDamage() > 0) {
            float worn = stack.getDamageValue() / (float) stack.getMaxDamage();
            rod.setDamageValue(Math.min(rod.getMaxDamage() - 1, Math.round(worn * rod.getMaxDamage())));
        }
        return rod;
    }
}
