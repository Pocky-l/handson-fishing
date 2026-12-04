package com.pockyl.handson_fishing.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.pockyl.handson_fishing.compat.Starcatcher;

import java.util.stream.Stream;

/**
 * The recipes the game crafts with leave out those of Starcatcher's retired rods ({@link Starcatcher#retiredRecipe}). Recipes are
 * registry entries here: a data file cannot take one away (the entry would be left unbound), so they stay in the registry and
 * only the crafting, the recipe book and recipe viewers go without them.
 */
@Mixin(RecipeMap.class)
public abstract class RecipeMapMixin {
    @Redirect(method = "create", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/HolderLookup;listElements()Ljava/util/stream/Stream;"))
    private static Stream<Holder.Reference<Recipe<?>>> handson_fishing$withoutRetiredRods(HolderLookup<Recipe<?>> recipes) {
        return recipes.listElements().filter(recipe -> !Starcatcher.retiredRecipe(recipe.key().identifier(), recipe.value()));
    }
}
