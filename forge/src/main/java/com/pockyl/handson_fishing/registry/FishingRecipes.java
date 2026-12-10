package com.pockyl.handson_fishing.registry;

import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.BlankRecipe;

/** The mod's own recipe types. */
public final class FishingRecipes {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,
            HandsOnFishing.MOD_ID);

    /** A stronger blank at a crafting table ({@link BlankRecipe}). */
    public static final RegistryObject<RecipeSerializer<BlankRecipe>> BLANK = SERIALIZERS.register("blank", BlankRecipe.Serializer::new);

    private FishingRecipes() {
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }
}
