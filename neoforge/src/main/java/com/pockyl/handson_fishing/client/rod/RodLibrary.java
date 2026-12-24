package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherTackle;
import com.pockyl.handson_fishing.compat.tide.TideTackle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.look.RodTints;
import com.pockyl.handson_fishing.rod.FloatItem;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/**
 * The baked part models of the rod's look, from one resource load: what the composed rods are made of and what is drawn
 * by code around them (float, hooks, baits, spoons).
 *
 * <p>Nothing here reads a part model's quads while the resources load, except the plain rods {@link RodModels} composes, and
 * those through {@link #composedEarly}: another mod's wrapper of a part model may look a sprite up in the texture atlas when
 * asked for its quads, and on the game's first load the atlas does not exist yet (a start that failed in a big pack, Discord
 * 1583370191759347803). Whatever a part model throws, the rod falls back to its item model and the model is named in the log.
 */
final class RodLibrary {
    /** A float's lowest point when its model has no quads to measure, in its own pixels. */
    private static final float DEFAULT_BOTTOM = 4.0F;
    /** Before the first resource load. */
    static final RodLibrary EMPTY = new RodLibrary(id -> null);
    private static volatile RodLibrary current = EMPTY;

    private final Function<ResourceLocation, BakedModel> models;
    /** The float models there are, by kind. */
    private final Map<String, BakedModel> floats = new HashMap<>();
    /** Each float's lowest point, in its own pixels: where the line goes on to the hook. Measured when first drawn. */
    private final Map<String, Float> bottoms = new ConcurrentHashMap<>();
    private final Map<String, BakedModel> hooks = new HashMap<>();
    private final Map<Item, BakedModel> baits = new HashMap<>();
    private final Map<String, BakedModel> spoons = new HashMap<>();
    /** Every look asked for since this resource load; empty for one that cannot be composed (no body, or a part that failed). */
    private final Map<Look, Optional<ComposedRod>> composed = new ConcurrentHashMap<>();
    /** The part models already named in the log as failing, each once per resource load. */
    private final Set<ResourceLocation> failed = ConcurrentHashMap.newKeySet();

    private RodLibrary(Function<ResourceLocation, BakedModel> models) {
        this.models = models;
        for (String kind : RodAssets.FLOATS) {
            BakedModel model = models.apply(RodAssets.floatModel(kind));
            if (model != null) {
                floats.put(kind, model);
            }
        }
        for (String name : RodAssets.HOOKS) {
            BakedModel hook = models.apply(RodAssets.hook(name));
            if (hook != null) {
                hooks.put(name, hook);
            }
        }
        for (String name : RodAssets.BAITS) {
            BakedModel bait = models.apply(RodAssets.bait(name));
            @SuppressWarnings("removal")
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("aquaculture", name));
            if (bait != null && item != null) {
                baits.put(item, bait);
            }
            if (bait != null) {
                StarcatcherTackle.baitsDrawnAs(name).forEach(drawn -> baits.put(drawn, bait));
            }
            if (bait != null) {
                TideTackle.baitsDrawnAs(name).forEach(drawn -> baits.put(drawn, bait));
            }
        }
        for (String metal : RodAssets.SPOONS) {
            BakedModel spoon = models.apply(RodAssets.spoon(metal));
            if (spoon != null) {
                spoons.put(metal, spoon);
            }
        }
    }

    /** The library of the models just baked; {@code models} answers null for a part no resource pack has. */
    static RodLibrary bake(Function<ResourceLocation, BakedModel> models) {
        RodLibrary library = new RodLibrary(models);
        current = library;
        return library;
    }

    static RodLibrary current() {
        return current;
    }

    /** A part model by its own id, null for one no resource pack has. */
    @Nullable
    BakedModel part(ResourceLocation id) {
        return models.apply(id);
    }

    /** The float model of {@code kind}; the classic (Aquaculture's bobber's) for a kind no resource pack has drawn. */
    @Nullable
    BakedModel floatModel(String kind) {
        return floats.get(drawnFloat(kind));
    }

    /** The lowest point of {@link #floatModel(String)}, in its own pixels; measured once, when first drawn. */
    float floatBottom(String kind) {
        String drawn = drawnFloat(kind);
        BakedModel model = floats.get(drawn);
        return model == null ? DEFAULT_BOTTOM : bottoms.computeIfAbsent(drawn, k -> lowest(RodAssets.floatModel(k), model));
    }

    private String drawnFloat(String kind) {
        return floats.containsKey(kind) ? kind : FloatItem.DEFAULT_KIND;
    }

    @Nullable
    BakedModel hook(@Nullable String name) {
        return name == null ? null : hooks.get(name);
    }

    @Nullable
    BakedModel bait(@Nullable Item item) {
        return item == null ? null : baits.get(item);
    }

    /** The spoon of {@code metal}; null for none or one no resource pack has drawn. */
    @Nullable
    BakedModel spoon(@Nullable String metal) {
        return metal == null ? null : spoons.get(metal);
    }

    /** Whether a resource pack has the body of {@code material}: the rods of that material can be composed. */
    boolean hasBody(RodMaterial material) {
        return models.apply(RodAssets.body(material)) != null;
    }

    /**
     * The rod as {@code look} has it, composed once and kept; null when it cannot be (its body is missing, or a part model
     * failed, see the class), so the item keeps its own model.
     */
    @Nullable
    ComposedRod composed(Look look) {
        return composed(look, true);
    }

    /**
     * The same while the resources load: a rod that fails now is not kept as failed, so it is composed again when first
     * drawn, with the atlas made.
     */
    @Nullable
    ComposedRod composedEarly(Look look) {
        return composed(look, false);
    }

    @Nullable
    private ComposedRod composed(Look look, boolean keepFailure) {
        Optional<ComposedRod> kept = composed.get(look);
        if (kept != null) {
            return kept.orElse(null);
        }
        ComposedRod rod;
        try {
            rod = compose(look);
        } catch (RuntimeException e) {
            report(e, look, keepFailure);
            if (!keepFailure) {
                return null;
            }
            rod = null;
        }
        composed.put(look, Optional.ofNullable(rod));
        return rod;
    }

    /** Names a failing part model in the log once per resource load; anything else that failed composing, each time. */
    private void report(RuntimeException e, Look look, boolean kept) {
        if (e instanceof QuadSet.PartFailure part && !failed.add(part.id)) {
            return;
        }
        HandsOnFishing.LOGGER.warn("Could not compose the rod {}: it keeps its item model{}", look,
                kept ? " until the resources are reloaded" : " for now, and is composed again when first drawn", e);
    }

    @Nullable
    private ComposedRod compose(Look look) {
        ResourceLocation bodyId = look.skin() == null ? RodAssets.body(look.material()) : RodAssets.skin(look.skin());
        BakedModel body = models.apply(bodyId);
        if (body == null && look.skin() != null) {
            // A skin no resource pack has: the blank under it.
            bodyId = RodAssets.body(look.material());
            body = models.apply(bodyId);
        }
        if (body == null) {
            return null;
        }
        BakedModel display = models.apply(RodAssets.DISPLAY);
        ItemTransforms transforms = display != null ? display.getTransforms() : body.getTransforms();
        QuadSet quads = parts(bodyId, body, look, true);
        // The same rod without its crank, for while the crank turns and is drawn apart (CastMotion).
        BakedModel crank = look.reel() != null ? models.apply(RodAssets.crank(look.reel())) : null;
        QuadSet still = crank != null ? parts(bodyId, body, look, false) : quads;
        return new ComposedRod(look.material(), look.cast(), quads, still, crank, transforms, body.getParticleIcon());
    }

    private QuadSet parts(ResourceLocation bodyId, BakedModel body, Look look, boolean crank) {
        QuadSet quads = new QuadSet().add(bodyId, body, QuadSet::plain);
        if (look.reel() != null) {
            // The guides come with the reel: a rod without one has its line tied to the tip.
            add(quads, RodAssets.GUIDES, QuadSet::plain);
            add(quads, RodAssets.reel(look.reel()), QuadSet::plain);
            if (crank) {
                add(quads, RodAssets.crank(look.reel()), QuadSet::plain);
            }
            if (look.line()) {
                ResourceLocation coil = RodAssets.coil(look.reel());
                add(quads, models.apply(coil) != null ? coil : RodAssets.COIL, QuadSet.colour(RodTints.LINE));
            }
        }
        return quads;
    }

    private void add(QuadSet quads, ResourceLocation id, IntUnaryOperator tint) {
        quads.add(id, models.apply(id), tint);
    }

    /**
     * What a composed rod is made of: the blank's material, its skin (null for a bare one), the reel on it (null for none), whether line is wound on that reel,
     * and whether it is cast (then nothing dangles from its tip).
     */
    record Look(RodMaterial material, @Nullable String skin, @Nullable String reel, boolean line, boolean cast) {
    }

    /** The lowest y of a model's quads, in pixels; {@link #DEFAULT_BOTTOM} when it has none or fails to give them. */
    private float lowest(ResourceLocation id, BakedModel model) {
        List<BakedQuad> quads;
        try {
            quads = new QuadSet().add(id, model, QuadSet::plain).all();
        } catch (QuadSet.PartFailure e) {
            if (failed.add(id)) {
                HandsOnFishing.LOGGER.warn("Could not measure the float {}: its line is tied at the default height", id, e);
            }
            return DEFAULT_BOTTOM;
        }
        float lowest = Float.MAX_VALUE;
        for (BakedQuad quad : quads) {
            int[] vertices = quad.getVertices();
            int stride = vertices.length / 4;
            for (int i = 0; i < 4; i++) {
                lowest = Math.min(lowest, Float.intBitsToFloat(vertices[i * stride + 1]) * 16.0F);
            }
        }
        return lowest == Float.MAX_VALUE ? DEFAULT_BOTTOM : lowest;
    }
}
