package com.pockyl.handson_fishing.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vectorwing.farmersdelight.common.crafting.CuttingBoardRecipe;

import com.pockyl.handson_fishing.angler.Fillets;

import java.util.List;

/**
 * {@link CuttingBoardRecipeMixin} for Farmer's Delight before 1.3.0, whose recipe is not given what lies on the board:
 * {@link CuttingBoardMixin} notes it. {@link FishingMixins} applies the one of the two whose method is there; compiled against the
 * newer one, so its target is not found then.
 */
@Mixin(CuttingBoardRecipe.class)
abstract class OldCuttingBoardRecipeMixin {
    @Inject(method = "rollResults(Lnet/minecraft/util/RandomSource;I)Ljava/util/List;", at = @At("RETURN"), cancellable = true,
            remap = false)
    private void handsonFishing$bySize(RandomSource random, int fortune, CallbackInfoReturnable<List<ItemStack>> callback) {
        callback.setReturnValue(Fillets.onBoard(Fillets.cutting(), callback.getReturnValue()));
    }
}
