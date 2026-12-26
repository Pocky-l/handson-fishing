package com.pockyl.handson_fishing.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity;

import com.pockyl.handson_fishing.angler.Fillets;

/**
 * Notes what lies on Farmer's Delight's cutting board while it is cut: before 1.3.0 its recipe is not told
 * ({@link OldCuttingBoardRecipeMixin}). The methods are Farmer's Delight's own, so they are not remapped.
 */
@Mixin(CuttingBoardBlockEntity.class)
abstract class CuttingBoardMixin {
    @Shadow(remap = false)
    public abstract ItemStack getStoredItem();

    @Inject(method = "processStoredItemUsingTool", at = @At("HEAD"), remap = false)
    private void handsonFishing$cutting(ItemStack tool, Player player, CallbackInfoReturnable<Boolean> callback) {
        Fillets.cutting(getStoredItem());
    }

    @Inject(method = "processStoredItemUsingTool", at = @At("RETURN"), remap = false)
    private void handsonFishing$cut(ItemStack tool, Player player, CallbackInfoReturnable<Boolean> callback) {
        Fillets.cutting(ItemStack.EMPTY);
    }
}
