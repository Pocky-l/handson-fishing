package com.pockyl.handson_fishing.rod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.registry.FishingRecipes;

import java.util.ArrayList;
import java.util.List;

/**
 * A stronger blank at a crafting table: the rod and {@link BlankMaterials#COST} of a material, by the rules of the hands (only
 * up or sideways, never the blank's own material). The rod comes out as the hands leave it: the new blank unworn, its parts,
 * enchantments and name kept. A shapeless recipe, so that the recipe book and recipe viewers (JEI, EMI) show it as one; the rod
 * it takes is shown as each blank that may take the material.
 */
public final class BlankRecipe extends ShapelessRecipe {
    private final RodMaterial material;

    public BlankRecipe(RodMaterial material) {
        super("", CraftingBookCategory.EQUIPMENT, blank(material), ingredients(material));
        this.material = material;
    }

    private static ItemStack blank(RodMaterial material) {
        ItemStack blank = new ItemStack(FishingItems.ROD.get());
        if (material != RodMaterial.WOODEN) {
            RodData.setMaterial(blank, material);
        }
        return blank;
    }

    private static NonNullList<Ingredient> ingredients(RodMaterial material) {
        List<ItemStack> rods = new ArrayList<>();
        for (RodMaterial from : RodMaterial.values()) {
            if (BlankMaterials.takes(from, material)) {
                rods.add(blank(from));
            }
        }
        NonNullList<Ingredient> ingredients = NonNullList.create();
        ingredients.add(Ingredient.of(rods.stream()));
        for (int i = 0; i < BlankMaterials.COST; i++) {
            ingredients.add(Ingredient.of(BlankMaterials.installedWith(material)));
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

    @Override
    public RecipeSerializer<?> getSerializer() {
        return FishingRecipes.BLANK.get();
    }

    /** {@code {"type": "handson_fishing:blank", "material": "iron"}}: the material is all a recipe names. */
    public static final class Serializer implements RecipeSerializer<BlankRecipe> {
        private static final MapCodec<BlankRecipe> CODEC = Codec.STRING.comapFlatMap(Serializer::installed, RodMaterial::modelName)
                .fieldOf("material").xmap(BlankRecipe::new, recipe -> recipe.material);
        private static final StreamCodec<RegistryFriendlyByteBuf, BlankRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> buffer.writeEnum(recipe.material), buffer -> new BlankRecipe(buffer.readEnum(RodMaterial.class)));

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
