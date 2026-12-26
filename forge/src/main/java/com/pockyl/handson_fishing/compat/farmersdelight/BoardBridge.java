package com.pockyl.handson_fishing.compat.farmersdelight;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipe;
import vectorwing.farmersdelight.common.crafting.ingredient.ChanceResult;
import vectorwing.farmersdelight.common.registry.ModItems;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;

/** Farmer's Delight's own classes, touched only with it installed ({@link com.pockyl.handson_fishing.compat.FarmersDelight}). */
public final class BoardBridge {
    private BoardBridge() {
    }

    /** The first sure result of the recipe the board takes for this fish and an iron knife, looked up as the board does. */
    public static ItemStack cut(Level level, ItemStack fish) {
        ItemStackHandler board = new ItemStackHandler(1);
        board.setStackInSlot(0, fish.copyWithCount(1));
        ItemStack knife = new ItemStack(ModItems.IRON_KNIFE.get());
        for (CuttingBoardRecipe recipe : level.getRecipeManager().getRecipesFor(ModRecipeTypes.CUTTING.get(), new RecipeWrapper(board), level)) {
            if (!recipe.getTool().test(knife)) {
                continue;
            }
            for (ChanceResult result : recipe.getRollableResults()) {
                if (result.getChance() >= 1.0F) {
                    return result.getStack().copy();
                }
            }
            return ItemStack.EMPTY;
        }
        return ItemStack.EMPTY;
    }
}
