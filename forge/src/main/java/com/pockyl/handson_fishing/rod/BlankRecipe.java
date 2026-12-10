package com.pockyl.handson_fishing.rod;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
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

    public BlankRecipe(ResourceLocation id, RodMaterial material) {
        this(id, material, ingredients(material));
    }

    private BlankRecipe(ResourceLocation id, RodMaterial material, NonNullList<Ingredient> ingredients) {
        super(id, "", CraftingBookCategory.EQUIPMENT, blank(material), ingredients);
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
    public boolean matches(CraftingContainer grid, Level level) {
        ItemStack rod = rod(grid);
        int count = 0;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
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
    public ItemStack assemble(CraftingContainer grid, RegistryAccess access) {
        ItemStack rod = rod(grid).copyWithCount(1);
        BlankMaterials.put(rod, material);
        return rod;
    }

    /** The only rod in the grid; empty with none or two. */
    private static ItemStack rod(CraftingContainer grid) {
        ItemStack found = ItemStack.EMPTY;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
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
        @Override
        public BlankRecipe fromJson(ResourceLocation id, JsonObject json) {
            String name = GsonHelper.getAsString(json, "material");
            RodMaterial material = RodMaterial.byName(name);
            if (material == null || BlankMaterials.installedWith(material) == null) {
                throw new JsonSyntaxException("No blank is installed as '" + name + "'");
            }
            return new BlankRecipe(id, material);
        }

        /**
         * The ingredients travel as items, as vanilla's do: on joining a server the recipes arrive before the tags, so a client that
         * rebuilt them from the material's tag would cache an empty tag and show a barrier in the recipe book, JEI and EMI.
         */
        @Override
        public BlankRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            RodMaterial material = buffer.readEnum(RodMaterial.class);
            NonNullList<Ingredient> ingredients = NonNullList.create();
            int count = buffer.readVarInt();
            for (int i = 0; i < count; i++) {
                ingredients.add(Ingredient.fromNetwork(buffer));
            }
            return new BlankRecipe(id, material, ingredients);
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, BlankRecipe recipe) {
            buffer.writeEnum(recipe.material);
            buffer.writeVarInt(recipe.getIngredients().size());
            for (Ingredient ingredient : recipe.getIngredients()) {
                ingredient.toNetwork(buffer);
            }
        }
    }
}
