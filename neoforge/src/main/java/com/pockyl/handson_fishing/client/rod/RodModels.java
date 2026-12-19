package com.pockyl.handson_fishing.client.rod;

import java.util.HashMap;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.Ramp;
import com.pockyl.handson_fishing.rod.RetiredRods;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.Dyes;

/**
 * Loads the rod's part models and puts the composed rods in place of the rods' item models (1.21.11 line: standalone models
 * of our own, and {@link RodItemModel} wrapping each rod's item model after baking).
 */
public final class RodModels {
    /** The part models the loaded resource packs have, by their id, with the key each was baked under. */
    private static volatile Map<Identifier, StandaloneModelKey<Part>> parts = Map.of();

    private RodModels() {
    }

    /** Asks for the part models, those that exist only: a missing one is a part not drawn yet, not an error to log. */
    public static void registerStandalone(ModelEvent.RegisterStandalone event) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        Map<Identifier, StandaloneModelKey<Part>> found = new HashMap<>();
        for (Identifier id : RodAssets.all()) {
            if (resources.getResource(id.withPath(path -> "models/" + path + ".json")).isPresent()) {
                StandaloneModelKey<Part> key = new StandaloneModelKey<>(id::toString);
                event.register(key, new SimpleUnbakedStandaloneModel<>(id, (model, baker, name) -> Part.bake(model, baker)));
                found.put(id, key);
            }
        }
        parts = Map.copyOf(found);
    }

    /** Our rod and the retired rods draw the composed rod in place of their item models. */
    public static void modifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Map<Identifier, ItemModel> items = event.getBakingResult().itemStackModels();
        int wrapped = wrap(items, FishingItems.ROD.getId());
        for (Identifier rod : RetiredRods.rods().keySet()) {
            wrapped += wrap(items, rod);
        }
        HandsOnFishing.LOGGER.debug("Rod models in place of {} item models", wrapped);
    }

    private static int wrap(Map<Identifier, ItemModel> items, Identifier item) {
        ItemModel model = items.get(item);
        if (model == null || model instanceof RodItemModel) {
            return 0;
        }
        items.put(item, new RodItemModel(model));
        return 1;
    }

    /** The part models of the load just baked go into a new library. */
    public static void bakingCompleted(ModelEvent.BakingCompleted event) {
        ModelManager manager = event.getModelManager();
        Map<Identifier, StandaloneModelKey<Part>> keys = parts;
        RodLibrary library = RodLibrary.bake(id -> {
            StandaloneModelKey<Part> key = keys.get(id);
            return key == null ? null : manager.getStandaloneModel(key);
        });
        HandsOnFishing.LOGGER.debug("Rod library of {} part models", keys.size());
    }

    public static void registerTintSources(IEventBus modBus) {
        // 26.4.1 line: tint source types are a client registry.
        DeferredRegister<MapCodec<? extends ItemTintSource>> tints =
                DeferredRegister.create(ClientRegistries.ITEM_TINT_SOURCE_TYPE, HandsOnFishing.MOD_ID);
        tints.register("tackle", () -> TackleTint.MAP_CODEC);
        tints.register(modBus);
    }

    /**
     * The part items in slots: a float's painted zone (tints 0-2) in its colour, its body (3-5) cream; a line's spool and a spoon's
     * painted back (0-2) in their colour.
     */
    record TackleTint(int index) implements ItemTintSource {
        static final MapCodec<TackleTint> MAP_CODEC = Codec.INT.fieldOf("index").xmap(TackleTint::new, TackleTint::index);

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity) {
            if (!Dyes.dyeable(stack)) {
                return -1;
            }
            Ramp ramp = DyeRamps.of(index < 3 ? Dyes.color(stack) : DyeRamps.FLOAT_BODY);
            return 0xFF000000 | ramp.tone(index % 3);
        }

        @Override
        public MapCodec<TackleTint> type() {
            return MAP_CODEC;
        }
    }
}
