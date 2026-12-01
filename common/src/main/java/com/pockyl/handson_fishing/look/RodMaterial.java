package com.pockyl.handson_fishing.look;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

/**
 * The materials of a rod's blank, each with its own blank, butt cap and tip top. Our rod (the blank built by hand) is any of
 * them; Aquaculture's four rods and vanilla's, retired from crafting but still in old worlds, each wear one.
 */
public enum RodMaterial {
    WOODEN("wooden", "minecraft", "fishing_rod"),
    IRON("iron", "aquaculture", "iron_fishing_rod"),
    GOLD("gold", "aquaculture", "gold_fishing_rod"),
    DIAMOND("diamond", "aquaculture", "diamond_fishing_rod"),
    NEPTUNIUM("neptunium", "aquaculture", "neptunium_fishing_rod");

    private final String modelName;
    private final ResourceLocation item;

    @SuppressWarnings("removal")
    RodMaterial(String modelName, String namespace, String path) {
        this.modelName = modelName;
        this.item = ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    /** The name its models go by: {@code item/rod/body/<name>}. */
    public String modelName() {
        return modelName;
    }

    /** The retired rod item of this material (vanilla's for wooden). */
    public ResourceLocation item() {
        return item;
    }

    /** Whether the rod keeps Aquaculture's hook, bait, line and bobber: all but vanilla's. */
    public boolean hasTackle() {
        return this != WOODEN;
    }

    /** The material of a retired rod item; null for any other item. */
    @Nullable
    public static RodMaterial of(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        for (RodMaterial material : values()) {
            if (material.item.equals(id)) {
                return material;
            }
        }
        return null;
    }

    /** The material of this model name; null for none. */
    @Nullable
    public static RodMaterial byName(String name) {
        for (RodMaterial material : values()) {
            if (material.modelName.equals(name)) {
                return material;
            }
        }
        return null;
    }
}
