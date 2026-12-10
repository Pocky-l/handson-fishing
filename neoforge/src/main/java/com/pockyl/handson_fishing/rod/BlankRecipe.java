package com.pockyl.handson_fishing.rod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;

import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingComponents;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.registry.FishingRecipes;

import java.util.ArrayList;
import java.util.List;

/**
 * A stronger blank at a crafting table: the rod and {@link BlankMaterials#COST} of a material, by the rules of the hands (only
 * up or sideways, never the blank's own material). The rod comes out as the hands leave it: the new blank unworn, its parts,
 * enchantments and name kept. A shapeless recipe, so that the recipe book and recipe viewers (JEI, EMI) show it as one; the rod
 * it takes is shown as each blank that may take the material.
 * <p>
 * 1.21.11 line: an ingredient is items, not stacks, so each blank is shown by its material component; and the material's tag
 * is taken from the lookup the recipe is read with (the tags are bound only after the recipes are read), then sent along to
 * clients with the recipe.
 */
public final class BlankRecipe extends ShapelessRecipe {
    private final RodMaterial material;
    private final Ingredient taken;

    public BlankRecipe(RodMaterial material, Ingredient taken) {
        super("", CraftingBookCategory.EQUIPMENT, blank(material), ingredients(material, taken));
        this.material = material;
        this.taken = taken;
    }

    private static ItemStack blank(RodMaterial material) {
        ItemStack blank = new ItemStack(FishingItems.ROD.get());
        if (material != RodMaterial.WOODEN) {
            RodData.setMaterial(blank, material);
        }
        return blank;
    }

    private static List<Ingredient> ingredients(RodMaterial material, Ingredient taken) {
        List<Ingredient> rods = new ArrayList<>();
        for (RodMaterial from : RodMaterial.values()) {
            if (BlankMaterials.takes(from, material)) {
                rods.add(from == RodMaterial.WOODEN ? Ingredient.of(FishingItems.ROD.get())
                        : DataComponentIngredient.of(false, FishingComponents.MATERIAL.get(), from.modelName(), FishingItems.ROD.get()));
            }
        }
        List<Ingredient> ingredients = new ArrayList<>();
        ingredients.add(CompoundIngredient.of(rods.toArray(Ingredient[]::new)));
        for (int i = 0; i < BlankMaterials.COST; i++) {
            ingredients.add(taken);
        }
        return ingredients;
    }

    /** One of our rods whose blank takes the material, and exactly {@link BlankMaterials#COST} of it, nothing else. */
    @Override
    public boolean matches(CraftingInput grid, Level level) {
        ItemStack rod = rod(grid);
        int count = 0;
        for (int slot = 0; slot < grid.size(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.isEmpty() || stack == rod) {
                continue;
            }
            if (BlankMaterials.installedBy(stack) != material) {
                return false;
            }
            count++;
        }
        return !rod.isEmpty() && count == BlankMaterials.COST && BlankMaterials.takes(RodData.material(rod), material);
    }

    @Override
    public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
        ItemStack rod = rod(grid).copyWithCount(1);
        BlankMaterials.put(rod, material);
        return rod;
    }

    /** The only rod in the grid; empty with none or two. */
    private static ItemStack rod(CraftingInput grid) {
        ItemStack found = ItemStack.EMPTY;
        for (int slot = 0; slot < grid.size(); slot++) {
            ItemStack stack = grid.getItem(slot);
            if (stack.is(FishingItems.ROD.get())) {
                if (!found.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                found = stack;
            }
        }
        return found;
    }

    /** Our own serializer, typed as the shapeless recipe's: an override may only narrow what it returns. */
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public RecipeSerializer<ShapelessRecipe> getSerializer() {
        return (RecipeSerializer) FishingRecipes.BLANK.get();
    }

    /** {@code {"type": "handson_fishing:blank", "material": "iron"}}: the material is all a recipe names. */
    public static final class Serializer implements RecipeSerializer<BlankRecipe> {
        private static final Codec<RodMaterial> MATERIAL = Codec.STRING.comapFlatMap(Serializer::installed, RodMaterial::modelName);
        private static final MapCodec<BlankRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                RegistryOps.retrieveGetter(Registries.ITEM),
                MATERIAL.fieldOf("material").forGetter(recipe -> recipe.material)
        ).apply(instance, (items, material) -> new BlankRecipe(material,
                Ingredient.of(items.getOrThrow(BlankMaterials.installedWith(material))))));
        private static final StreamCodec<RegistryFriendlyByteBuf, BlankRecipe> STREAM_CODEC = StreamCodec.composite(
                StreamCodec.of((RegistryFriendlyByteBuf buffer, RodMaterial material) -> buffer.writeEnum(material),
                        buffer -> buffer.readEnum(RodMaterial.class)), recipe -> recipe.material,
                Ingredient.CONTENTS_STREAM_CODEC, recipe -> recipe.taken,
                BlankRecipe::new);

        private static DataResult<RodMaterial> installed(String name) {
            RodMaterial material = RodMaterial.byName(name);
            return material == null || BlankMaterials.installedWith(material) == null
                    ? DataResult.error(() -> "No blank is installed as '" + name + "'")
                    : DataResult.success(material);
        }

        @Override
        public MapCodec<BlankRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, BlankRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
