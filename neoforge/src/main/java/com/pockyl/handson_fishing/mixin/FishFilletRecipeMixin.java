package com.pockyl.handson_fishing.mixin;

import com.teammetallurgy.aquaculture.item.crafting.FishFilletRecipe;
import net.minecraft.core.NonNullList;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.pockyl.handson_fishing.angler.Fillets;

/**
 * Aquaculture's fish and fillet knife in a crafting grid, paid by the fish's size ({@link Fillets}): a weighed fish gives fillets
 * by the size it is drawn at, a big one a stack at a time. No recipe of our own beside Aquaculture's: two recipes matching one grid
 * would be picked in no fixed order. The targets are Aquaculture's own methods for a crafting grid, named so in its released jar too
 * (1.21.1: Mojang names at runtime, nothing is remapped).
 */
@Mixin(FishFilletRecipe.class)
abstract class FishFilletRecipeMixin {
    @Inject(method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)"
            + "Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true)
    private void handsonFishing$bySize(CraftingInput grid, HolderLookup.Provider access, CallbackInfoReturnable<ItemStack> callback) {
        ItemStack fillets = Fillets.assemble(grid);
        if (fillets != null) {
            callback.setReturnValue(fillets);
        }
    }

    @Inject(method = "getRemainingItems(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/core/NonNullList;",
            at = @At("RETURN"))
    private void handsonFishing$rest(CraftingInput grid, CallbackInfoReturnable<NonNullList<ItemStack>> callback) {
        Fillets.remaining(grid, callback.getReturnValue());
    }
}
