package com.pockyl.handson_fishing.compat;

import com.google.gson.JsonElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ModifyRecipeJsonsEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.lavafishing.LavaFishingTackle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Lava Fishing (by TeamSunset), optional; it needs Aquaculture. Nothing of it is called: its hooks are Aquaculture's hooks with
 * the fluid lava (through {@link Aquaculture}), its fish, junk and treasure fill Aquaculture's lava tables, which our lava roll
 * reads ({@code tackle/LavaRoll}), and its fish are Aquaculture's fish items with our weights in data. Here: its two rods retired
 * as Aquaculture's (as our blanks of their material), and what its hooks give on our rod ({@link LavaFishingTackle}, ids only).
 */
public final class LavaFishing {
    public static final String MOD_ID = LavaFishingTackle.NS;

    private LavaFishing() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /** Its retired rods by item id, each with the material it is drawn and replaced as. */
    public static Map<Identifier, RodMaterial> rods() {
        return LavaFishingTackle.rods();
    }

    /** The material of one of its rods, null for any other item. */
    @Nullable
    public static RodMaterial rod(Item item) {
        return rods().get(BuiltInRegistries.ITEM.getKey(item));
    }

    /** Its rods that exist in this game (for tabs and recipe viewers). */
    public static List<ItemStack> rodStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (Identifier id : rods().keySet()) {
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item != Items.AIR) {
                stacks.add(new ItemStack(item));
            }
        }
        return stacks;
    }

    /** What one of its hooks gives on our rod besides lava, by Aquaculture's hook name; null for any other. */
    @Nullable
    public static TackleTable.Part hookPart(String name) {
        return LavaFishingTackle.hookPart(name);
    }

    /** Its retired rods' recipes left out as the recipes are read (its crafting and smithing would make them again). */
    public static void register() {
        if (loaded()) {
            NeoForge.EVENT_BUS.addListener((ModifyRecipeJsonsEvent event) -> dropRetiredRecipes(event.getRecipeJsons()));
        }
    }

    /** Leaves the recipes of its retired rods out of the recipes being loaded. */
    private static void dropRetiredRecipes(Map<Identifier, JsonElement> recipes) {
        if (Loaded.VALUE) {
            int dropped = LavaFishingTackle.dropRecipes(recipes);
            HandsOnFishing.LOGGER.debug("Left out {} recipes of Lava Fishing's retired rods", dropped);
        }
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
