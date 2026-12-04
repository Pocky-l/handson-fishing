package com.pockyl.handson_fishing.compat.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.rod.RetiredRods;

/**
 * JEI hides the retired rods: our rod, built by hand, is the only one to make (their recipes are gone by data already). The
 * fillet tells that a bigger fish gives more.
 */
@JeiPlugin
public final class FishingJeiPlugin implements IModPlugin {
    private static final ResourceLocation ID = HandsOnFishing.id("jei");

    @Override
    public ResourceLocation getPluginUid() {
        return ID;
    }

    /** Aquaculture's fillet recipes show its fixed amounts: the fillet says that a bigger fish gives more. */
    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        ItemStack fillet = Aquaculture.fillet(1);
        if (!fillet.isEmpty()) {
            registration.addIngredientInfo(fillet, VanillaTypes.ITEM_STACK, Component.translatable("jei." + HandsOnFishing.MOD_ID + ".fillets"));
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        runtime.getIngredientManager().removeIngredientsAtRuntime(VanillaTypes.ITEM_STACK, RetiredRods.stacks());
    }
}
