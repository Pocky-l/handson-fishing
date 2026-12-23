package com.pockyl.handson_fishing.rod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.RodMaterial;

/**
 * What our rod keeps on its stack besides its tackle (hook, bait, line and bobber in the tag {@code Inventory}, {@link RodTackle}): the
 * blank's material and its skin, the reel and the lure (a spoon), under the tag {@code handson_fishing}. Read without Diegesis, so the item,
 * its model and its casting know them anywhere.
 */
public final class RodData {
    public static final String KEY = HandsOnFishing.MOD_ID;
    private static final String MATERIAL = "Material";
    private static final String SKIN = "Skin";
    private static final String REEL = "Reel";
    private static final String LURE = "Lure";
    /** Our reels are named {@code <kind>_reel}; their models {@code item/rod/reel/<kind>}. */
    private static final String REEL_SUFFIX = "_reel";

    private RodData() {
    }

    /** The blank's material; wooden until another was installed. */
    public static RodMaterial material(ItemStack stack) {
        CompoundTag own = stack.getTagElement(KEY);
        RodMaterial material = own == null ? null : RodMaterial.byName(own.getString(MATERIAL));
        return material == null ? RodMaterial.WOODEN : material;
    }

    public static void setMaterial(ItemStack stack, RodMaterial material) {
        stack.getOrCreateTagElement(KEY).putString(MATERIAL, material.modelName());
    }

    /** The name of the blank's skin ({@link RodSkins}); null for a bare blank or a skin not known. */
    @Nullable
    public static String skin(ItemStack stack) {
        CompoundTag own = stack.getTagElement(KEY);
        String skin = own == null ? "" : own.getString(SKIN);
        return !skin.isEmpty() && !RodSkins.part(skin).isEmpty() ? skin : null;
    }

    public static void setSkin(ItemStack stack, String skin) {
        stack.getOrCreateTagElement(KEY).putString(SKIN, skin);
    }

    /** The reel on the rod, empty without one. */
    public static ItemStack reel(ItemStack stack) {
        CompoundTag own = stack.getTagElement(KEY);
        return own == null || !own.contains(REEL, Tag.TAG_COMPOUND) ? ItemStack.EMPTY : ItemStack.of(own.getCompound(REEL));
    }

    public static void setReel(ItemStack stack, ItemStack reel) {
        if (reel.isEmpty()) {
            CompoundTag own = stack.getTagElement(KEY);
            if (own != null) {
                own.remove(REEL);
            }
            return;
        }
        stack.getOrCreateTagElement(KEY).put(REEL, reel.save(new CompoundTag()));
    }

    /** The kind of reel on the rod, as its models are named ({@code wooden}); null without a reel. Cheap: reads the id only. */
    @Nullable
    public static String reelKind(ItemStack stack) {
        CompoundTag own = stack.getTagElement(KEY);
        if (own == null || !own.contains(REEL, Tag.TAG_COMPOUND)) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(own.getCompound(REEL).getString("id"));
        if (id == null) {
            return null;
        }
        String path = id.getPath();
        return path.endsWith(REEL_SUFFIX) ? path.substring(0, path.length() - REEL_SUFFIX.length()) : path;
    }

    /** The lure clipped to the line's end in place of the float and the hook (a spoon), empty without one. */
    public static ItemStack lure(ItemStack stack) {
        CompoundTag own = stack.getTagElement(KEY);
        return own == null || !own.contains(LURE, Tag.TAG_COMPOUND) ? ItemStack.EMPTY : ItemStack.of(own.getCompound(LURE));
    }

    public static void setLure(ItemStack stack, ItemStack lure) {
        if (lure.isEmpty()) {
            CompoundTag own = stack.getTagElement(KEY);
            if (own != null) {
                own.remove(LURE);
            }
            return;
        }
        stack.getOrCreateTagElement(KEY).put(LURE, lure.save(new CompoundTag()));
    }

    /** The lure's saved stack, null without one: for readers that cache by it. */
    @Nullable
    public static CompoundTag lureTag(ItemStack stack) {
        CompoundTag own = stack.getTagElement(KEY);
        return own == null || !own.contains(LURE, Tag.TAG_COMPOUND) ? null : own.getCompound(LURE);
    }

    /** Whether a lure is on: then the float, the hook and the bait stay in their slots unused. Cheap: reads the tag only. */
    public static boolean hasLure(ItemStack stack) {
        CompoundTag own = stack.getTagElement(KEY);
        return own != null && own.contains(LURE, Tag.TAG_COMPOUND);
    }

    public static boolean hasLine(ItemStack stack) {
        return !RodTackle.line(stack).isEmpty();
    }

    /** What keeps the rod from casting, as the player is told it; null when it can cast. */
    @Nullable
    public static Component missing(ItemStack stack) {
        if (!hasLine(stack)) {
            return Component.translatable("message.handson_fishing.rod.no_line", HandsOnFishing.sneakKey());
        }
        return null;
    }
}
