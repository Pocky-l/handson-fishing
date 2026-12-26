package com.pockyl.handson_fishing.compat.farmersdelight;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipeInput;
import vectorwing.farmersdelight.common.crafting.ingredient.ChanceResult;
import vectorwing.farmersdelight.common.registry.ModItems;
import vectorwing.farmersdelight.common.registry.ModRecipeTypes;

/** Farmer's Delight's own classes, touched only with it installed ({@link com.pockyl.handson_fishing.compat.FarmersDelight}). */
public final class BoardBridge {
    private BoardBridge() {
    }

    /** The first sure result of the recipe the board takes for this fish and an iron knife, looked up as the board does. */
    public static ItemStack cut(Level level, ItemStack fish) {
        CuttingBoardRecipeInput board = new CuttingBoardRecipeInput(fish.copyWithCount(1), new ItemStack(ModItems.IRON_KNIFE.get()));
        return level.getRecipeManager().getRecipeFor(ModRecipeTypes.CUTTING.get(), board, level)
                .flatMap(recipe -> recipe.value().getRollableResults().stream().filter(result -> result.chance() >= 1.0F).findFirst())
                .map(ChanceResult::stack).map(ItemStack::copy).orElse(ItemStack.EMPTY);
    }
}
