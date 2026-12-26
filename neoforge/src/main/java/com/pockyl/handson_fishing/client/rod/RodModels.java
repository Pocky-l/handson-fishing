package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.minecraft.core.registries.BuiltInRegistries;

import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.journal.JournalModel;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.Ramp;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.Dyes;
import com.pockyl.handson_fishing.rod.RetiredRods;
import com.pockyl.handson_fishing.rod.RodParts;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Puts the composed rod in place of the rod items' models on every resource load, and colours its dyed parts. */
public final class RodModels {
    /** The part models the loaded resource packs have. */
    private static final Set<ResourceLocation> PRESENT = ConcurrentHashMap.newKeySet();

    private RodModels() {
    }

    /** Asks for the part models, those that exist only: a missing one is a part not drawn yet, not an error to log. */
    public static void registerAdditional(ModelEvent.RegisterAdditional event) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        PRESENT.clear();
        for (ResourceLocation id : RodAssets.all()) {
            if (resources.getResource(id.withPath(path -> "models/" + path + ".json")).isPresent()) {
                PRESENT.add(id);
                event.register(ModelResourceLocation.standalone(id));
            }
        }
        event.register(ModelResourceLocation.standalone(JournalModel.BOOK));
    }

    public static void modifyBakingResult(ModelEvent.ModifyBakingResult event) {
        compose(event.getModels(), PRESENT);
        JournalModel.replace(event.getModels());
    }

    /**
     * Puts the rod models in {@code models}, the part models {@code present} being there; how many rods it replaced. Never
     * throws: the rods' look must not stop a resource load (which would roll the resource packs back and fail the game's start),
     * so a rod that cannot be composed keeps its item model and the failure is logged (see {@link RodLibrary}).
     */
    public static int compose(Map<ModelResourceLocation, BakedModel> models, Set<ResourceLocation> present) {
        int composed = 0;
        try {
            RodLibrary library = RodLibrary.bake(id -> present.contains(id) ? models.get(ModelResourceLocation.standalone(id)) : null);
            // Our rod: the bare blank until the stack says more.
            composed += replace(models, FishingItems.ROD.getId(), new RodLibrary.Look(RodMaterial.WOODEN, null, null, false, false), library);
            // The retired rods keep the full look phase 1 gave them (Tide's too, each as its material).
            for (Map.Entry<ResourceLocation, RodMaterial> rod : RetiredRods.rods().entrySet()) {
                composed += replace(models, rod.getKey(), new RodLibrary.Look(rod.getValue(), null, "wooden", true, false), library);
            }
        } catch (RuntimeException e) {
            HandsOnFishing.LOGGER.error("Could not compose the rod models: the rods not composed yet keep their item models", e);
        }
        HandsOnFishing.LOGGER.debug("Composed {} rod models from {} part models", composed, present.size());
        return composed;
    }

    private static int replace(Map<ModelResourceLocation, BakedModel> models, ResourceLocation item, RodLibrary.Look plainLook,
            RodLibrary library) {
        ModelResourceLocation key = ModelResourceLocation.inventory(item);
        BakedModel own = models.get(key);
        if (own == null || !library.hasBody(plainLook.material())) {
            return 0;
        }
        ComposedRod plain = library.composedEarly(plainLook);
        models.put(key, new RodModel(library, plainLook, plain != null ? plain : own));
        return 1;
    }

    /**
     * The rods' tint indices take the stack's ramps: the line on the reel, the bands, the icon's line and float. The line and float
     * items take their own colour's.
     */
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        ItemColor color = (stack, index) -> {
            RodParts parts = index < 0 ? null : RodParts.of(stack);
            return parts == null ? -1 : 0xFF000000 | parts.tint(index);
        };
        event.register(color, FishingItems.ROD.get());
        for (ResourceLocation id : RetiredRods.rods().keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item != null && item != Items.AIR) {
                event.register(color, item);
            }
        }
        // The part items in slots: a float's painted zone (0-2) in its colour, its body (3-5) cream; a line's spool (0-2) in its colour.
        ItemColor tackle = (stack, index) -> {
            if (index < 0 || !Dyes.dyeable(stack)) {
                return -1;
            }
            Ramp ramp = DyeRamps.of(index < 3 ? Dyes.color(stack) : DyeRamps.FLOAT_BODY);
            return 0xFF000000 | ramp.tone(index % 3);
        };
        FishingItems.LINES.forEach(line -> event.register(tackle, line.get()));
        FishingItems.FLOATS.forEach(item -> event.register(tackle, item.get()));
        // A spoon's painted back (0-2) in its colour.
        FishingItems.SPOONS.forEach(item -> event.register(tackle, item.get()));
        // Aquaculture's line, undyed a light monofilament: registered after Aquaculture's own handler, so it wins.
        Aquaculture.registerItemColors(event);
    }
}
