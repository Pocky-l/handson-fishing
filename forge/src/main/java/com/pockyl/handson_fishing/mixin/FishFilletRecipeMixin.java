package com.pockyl.handson_fishing.mixin;

import com.teammetallurgy.aquaculture.item.crafting.FishFilletRecipe;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.inventory.CraftingContainer;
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
 * (only the bridges to them carry the game's runtime names), so they are not remapped.
 */
@Mixin(FishFilletRecipe.class)
abstract class FishFilletRecipeMixin {
    @Inject(method = "assemble(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/core/RegistryAccess;)"
            + "Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), cancellable = true, remap = false)
    private void handsonFishing$bySize(CraftingContainer grid, RegistryAccess access, CallbackInfoReturnable<ItemStack> callback) {
        ItemStack fillets = Fillets.assemble(grid);
        if (fillets != null) {
            callback.setReturnValue(fillets);
        }
    }

    @Inject(method = "getRemainingItems(Lnet/minecraft/world/inventory/CraftingContainer;)Lnet/minecraft/core/NonNullList;",
            at = @At("RETURN"), remap = false)
    private void handsonFishing$rest(CraftingContainer grid, CallbackInfoReturnable<NonNullList<ItemStack>> callback) {
        Fillets.remaining(grid, callback.getReturnValue());
    }
}
