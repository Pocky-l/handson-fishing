package com.pockyl.handson_fishing.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipe;

import com.pockyl.handson_fishing.angler.Fillets;

import java.util.List;

/**
 * A weighed fish on Farmer's Delight's cutting board gives slices by its size ({@link Fillets#onBoard}), whatever recipe cuts it.
 * Hands-On Delight cuts through the same board. The method is Farmer's Delight's own, so it is not remapped; an older one without
 * the board's contents in its hands is left as it is.
 */
@Mixin(CuttingBoardRecipe.class)
abstract class CuttingBoardRecipeMixin {
    @Inject(method = "rollResults(Lnet/minecraft/util/RandomSource;ILnet/neoforged/neoforge/items/wrapper/RecipeWrapper;)Ljava/util/List;",
            at = @At("RETURN"), cancellable = true, remap = false)
    private void handsonFishing$bySize(RandomSource random, int fortune, RecipeWrapper board,
            CallbackInfoReturnable<List<ItemStack>> callback) {
        callback.setReturnValue(Fillets.onBoard(board.getItem(0), callback.getReturnValue()));
    }
}
