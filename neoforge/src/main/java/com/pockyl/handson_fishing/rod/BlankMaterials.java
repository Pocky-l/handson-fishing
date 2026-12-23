package com.pockyl.handson_fishing.rod;

import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.look.RodMaterial;

/**
 * What each blank material does for our rod, as Aquaculture's rods of that material did: uses, enchantability, the anvil's
 * repair material, and what the player carries to the blank to install it (as many as Aquaculture's rod recipe took).
 */
public final class BlankMaterials {
    /** How many of the material installing a blank takes: Aquaculture's rod recipes use three. */
    public static final int COST = 3;

    @SuppressWarnings("removal")
    private static final TagKey<Item> NEPTUNIUM_INGOTS = ItemTags.create(Identifier.fromNamespaceAndPath("c", "ingots/neptunium"));

    private BlankMaterials() {
    }

    /** Uses before the rod breaks: vanilla's rod for wood, Aquaculture's rods for the rest. */
    public static int uses(RodMaterial material) {
        return switch (material) {
            case WOODEN -> 64;
            case IRON -> 125;
            case GOLD -> 55;
            case DIAMOND -> 450;
            case NEPTUNIUM -> 1000;
        };
    }

    /** Enchantability: vanilla's rod for wood, the tier's for the rest (as Aquaculture's rods). */
    public static int enchantability(RodMaterial material) {
        return material == RodMaterial.WOODEN ? 1 : tier(material).enchantmentValue();
    }

    /** What repairs it at an anvil. */
    public static Ingredient repair(RodMaterial material) {
        return Ingredient.of(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOrThrow(repairTag(material)));
    }

    /** What repairs it, as the tag its {@code repairable} component holds. */
    public static TagKey<Item> repairTag(RodMaterial material) {
        return material == RodMaterial.WOODEN ? ItemTags.PLANKS : tier(material).repairItems();
    }

    /**
     * 1.21.11 line: enchantability and repair are a stack's components; a blank of another material gets them as it gets the
     * material (the item's own are wood's).
     */
    public static void apply(net.minecraft.world.item.ItemStack stack, RodMaterial material) {
        stack.set(net.minecraft.core.component.DataComponents.ENCHANTABLE,
                new net.minecraft.world.item.enchantment.Enchantable(enchantability(material)));
        stack.set(net.minecraft.core.component.DataComponents.REPAIRABLE,
                new net.minecraft.world.item.enchantment.Repairable(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOrThrow(repairTag(material))));
    }

    private static net.minecraft.world.item.ToolMaterial tier(RodMaterial material) {
        return switch (material) {
            case WOODEN -> net.minecraft.world.item.ToolMaterial.WOOD;
            case IRON -> net.minecraft.world.item.ToolMaterial.IRON;
            case GOLD -> net.minecraft.world.item.ToolMaterial.GOLD;
            case DIAMOND -> net.minecraft.world.item.ToolMaterial.DIAMOND;
            // Aquaculture's neptunium; without it no neptunium is installed, and an old neptunium rod enchants as netherite.
            case NEPTUNIUM -> {
                net.minecraft.world.item.ToolMaterial neptunium = Aquaculture.neptunium();
                yield neptunium == null ? net.minecraft.world.item.ToolMaterial.NETHERITE : neptunium;
            }
        };
    }

    /** What the player carries to the blank to install this material; null for wood, which only the crafted blank is. */
    @Nullable
    public static TagKey<Item> installedWith(RodMaterial material) {
        return switch (material) {
            case WOODEN -> null;
            case IRON -> net.neoforged.neoforge.common.Tags.Items.INGOTS_IRON;
            case GOLD -> net.neoforged.neoforge.common.Tags.Items.INGOTS_GOLD;
            case DIAMOND -> net.neoforged.neoforge.common.Tags.Items.GEMS_DIAMOND;
            case NEPTUNIUM -> NEPTUNIUM_INGOTS;
        };
    }

    /** The material a carried stack installs; null when it installs none. */
    @Nullable
    public static RodMaterial installedBy(ItemStack stack) {
        for (RodMaterial material : RodMaterial.values()) {
            TagKey<Item> tag = installedWith(material);
            if (tag != null && stack.is(tag)) {
                return material;
            }
        }
        return null;
    }

    /**
     * How far up a material is: a blank only goes up or sideways (iron and gold), so a diamond or neptunium blank is never
     * turned into a lesser one by a stack of ingots carried to it.
     */
    private static int rank(RodMaterial material) {
        return switch (material) {
            case WOODEN -> 0;
            case IRON, GOLD -> 1;
            case DIAMOND -> 2;
            case NEPTUNIUM -> 3;
        };
    }

    /** Whether {@code carried} installs on {@code rod}: enough of a material other than the blank's own, and not a lesser one. */
    public static boolean installs(ItemStack rod, ItemStack carried) {
        RodMaterial material = installedBy(carried);
        return material != null && carried.getCount() >= COST && takes(RodData.material(rod), material);
    }

    /**
     * The stack a new blank is paid with when a tracked hand (VR) lets {@code piece} go at the rod: the hand holds one piece, of any
     * stack, so another stack of the same in the inventory pays when the piece's own is short. {@code piece} itself when none does.
     */
    public static ItemStack paidWith(Player player, ItemStack piece) {
        if (installedBy(piece) == null || piece.getCount() >= COST) {
            return piece;
        }
        for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
            if (stack.getCount() >= COST && ItemStack.isSameItemSameComponents(stack, piece)) {
                return stack;
            }
        }
        return piece;
    }

    /** Whether a blank of {@code current} takes {@code material}: another one, and not a lesser one. In the hands and the grid alike. */
    public static boolean takes(RodMaterial current, RodMaterial material) {
        return material != current && installedWith(material) != null && rank(material) >= rank(current);
    }

    /**
     * Installs the material {@code carried} is, taking {@link #COST} of it. Returns false (and takes nothing) when it does not
     * {@linkplain #installs install}.
     */
    public static boolean install(ItemStack rod, ItemStack carried) {
        RodMaterial material = installedBy(carried);
        if (material == null || !installs(rod, carried)) {
            return false;
        }
        carried.shrink(COST);
        put(rod, material);
        return true;
    }

    /**
     * Puts a blank of {@code material} on the rod: the blank is new, so its wear starts at zero, while its enchantments, name and
     * parts stay.
     */
    static void put(ItemStack rod, RodMaterial material) {
        RodData.setMaterial(rod, material);
        rod.setDamageValue(0);
    }
}
