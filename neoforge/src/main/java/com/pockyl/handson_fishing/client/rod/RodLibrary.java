package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherTackle;
import com.pockyl.handson_fishing.compat.tide.TideTackle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.look.RodTints;
import com.pockyl.handson_fishing.rod.FloatItem;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The baked part models of the rod's look, from one resource load: what the composed rods are made of and what is drawn
 * by code around them (float, hooks, baits, spoons).
 */
final class RodLibrary {
    /** Before the first resource load. */
    static final RodLibrary EMPTY = new RodLibrary(id -> null);
    private static volatile RodLibrary current = EMPTY;

    private final Function<ResourceLocation, BakedModel> models;
    /** The classic float, Aquaculture's bobber's. */
    @Nullable
    final BakedModel floatModel;
    /** The classic float model's lowest point, in its own pixels: where the line goes on to the hook. */
    final float floatBottom;
    /** The float models there are, by kind, each with its lowest point. */
    private final Map<String, Hung> floats = new HashMap<>();
    private final Map<String, BakedModel> hooks = new HashMap<>();
    private final Map<Item, BakedModel> baits = new HashMap<>();
    private final Map<String, BakedModel> spoons = new HashMap<>();
    /** Every look asked for since this resource load. */
    private final Map<Look, ComposedRod> composed = new ConcurrentHashMap<>();

    private RodLibrary(Function<ResourceLocation, BakedModel> models) {
        this.models = models;
        for (String kind : RodAssets.FLOATS) {
            BakedModel model = models.apply(RodAssets.floatModel(kind));
            if (model != null) {
                floats.put(kind, new Hung(model, lowest(model)));
            }
        }
        Hung classic = floats.get(FloatItem.DEFAULT_KIND);
        this.floatModel = classic == null ? null : classic.model();
        this.floatBottom = classic == null ? 4.0F : classic.bottom();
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

    /** The float model of {@code kind}; the classic for a kind no resource pack has drawn. */
    @Nullable
    BakedModel floatModel(String kind) {
        Hung hung = floats.get(kind);
        return hung != null ? hung.model() : floatModel;
    }

    /** The lowest point of {@link #floatModel(String)}, in its own pixels. */
    float floatBottom(String kind) {
        Hung hung = floats.get(kind);
        return hung != null ? hung.bottom() : floatBottom;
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

    /**
     * The rod as {@code look} has it, composed once and kept; null when its body is missing (no resource pack has it), so the
     * item keeps its own model.
     */
    @Nullable
    ComposedRod composed(Look look) {
        ComposedRod rod = composed.get(look);
        if (rod == null && !composed.containsKey(look)) {
            rod = compose(look);
            if (rod != null) {
                composed.put(look, rod);
            }
        }
        return rod;
    }

    @Nullable
    private ComposedRod compose(Look look) {
        BakedModel body = models.apply(RodAssets.body(look.material()));
        if (body == null) {
            return null;
        }
        BakedModel display = models.apply(RodAssets.DISPLAY);
        ItemTransforms transforms = display != null ? display.getTransforms() : body.getTransforms();
        QuadSet quads = parts(body, look, true);
        // The same rod without its crank, for while the crank turns and is drawn apart (CastMotion).
        BakedModel crank = look.reel() != null ? models.apply(RodAssets.crank(look.reel())) : null;
        QuadSet still = crank != null ? parts(body, look, false) : quads;
        return new ComposedRod(look.material(), look.cast(), quads, still, crank, transforms, body.getParticleIcon());
    }

    private QuadSet parts(BakedModel body, Look look, boolean crank) {
        QuadSet quads = new QuadSet().add(body, QuadSet::plain);
        if (look.reel() != null) {
            // The guides come with the reel: a rod without one has its line tied to the tip.
            quads.add(models.apply(RodAssets.GUIDES), QuadSet::plain);
            quads.add(models.apply(RodAssets.reel(look.reel())), QuadSet::plain);
            if (crank) {
                quads.add(models.apply(RodAssets.crank(look.reel())), QuadSet::plain);
            }
            if (look.line()) {
                BakedModel coil = models.apply(RodAssets.coil(look.reel()));
                quads.add(coil != null ? coil : models.apply(RodAssets.COIL), QuadSet.colour(RodTints.LINE));
            }
        }
        return quads;
    }

    /**
     * What a composed rod is made of: the blank's material, the reel on it (null for none), whether line is wound on that reel,
     * and whether it is cast (then nothing dangles from its tip).
     */
    record Look(RodMaterial material, @Nullable String reel, boolean line, boolean cast) {
    }

    /** A model hung on the line, with its lowest point in its own pixels. */
    private record Hung(BakedModel model, float bottom) {
    }

    /** The lowest y of a model's quads, in pixels. */
    private static float lowest(BakedModel model) {
        float lowest = Float.MAX_VALUE;
        for (BakedQuad quad : new QuadSet().add(model, QuadSet::plain).all()) {
            int[] vertices = quad.getVertices();
            int stride = vertices.length / 4;
            for (int i = 0; i < 4; i++) {
                lowest = Math.min(lowest, Float.intBitsToFloat(vertices[i * stride + 1]) * 16.0F);
            }
        }
        return lowest == Float.MAX_VALUE ? 4.0F : lowest;
    }
}
