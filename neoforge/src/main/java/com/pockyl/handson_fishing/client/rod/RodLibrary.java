package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherTackle;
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

    private final Function<Identifier, Part> models;
    /** The classic float, Aquaculture's bobber's. */
    @Nullable
    final Part floatModel;
    /** The classic float model's lowest point, in its own pixels: where the line goes on to the hook. */
    final float floatBottom;
    /** The float models there are, by kind, each with its lowest point. */
    private final Map<String, Hung> floats = new HashMap<>();
    private final Map<String, Part> hooks = new HashMap<>();
    private final Map<Item, Part> baits = new HashMap<>();
    private final Map<String, Part> spoons = new HashMap<>();
    /** Every look asked for since this resource load. */
    private final Map<Look, ComposedRod> composed = new ConcurrentHashMap<>();

    private RodLibrary(Function<Identifier, Part> models) {
        this.models = models;
        for (String kind : RodAssets.FLOATS) {
            Part model = models.apply(RodAssets.floatModel(kind));
            if (model != null) {
                floats.put(kind, new Hung(model, lowest(model)));
            }
        }
        Hung classic = floats.get(FloatItem.DEFAULT_KIND);
        this.floatModel = classic == null ? null : classic.model();
        this.floatBottom = classic == null ? 4.0F : classic.bottom();
        for (String name : RodAssets.HOOKS) {
            Part hook = models.apply(RodAssets.hook(name));
            if (hook != null) {
                hooks.put(name, hook);
            }
        }
        for (String name : RodAssets.BAITS) {
            Part bait = models.apply(RodAssets.bait(name));
            @SuppressWarnings("removal")
            Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("aquaculture", name));
            if (bait != null && item != null) {
                baits.put(item, bait);
            }
            if (bait != null) {
                StarcatcherTackle.baitsDrawnAs(name).forEach(drawn -> baits.put(drawn, bait));
            }
        }
        for (String metal : RodAssets.SPOONS) {
            Part spoon = models.apply(RodAssets.spoon(metal));
            if (spoon != null) {
                spoons.put(metal, spoon);
            }
        }
    }

    /** The library of the models just baked; {@code models} answers null for a part no resource pack has. */
    static RodLibrary bake(Function<Identifier, Part> models) {
        RodLibrary library = new RodLibrary(models);
        current = library;
        return library;
    }

    static RodLibrary current() {
        return current;
    }

    /** A part model by its own id, null for one no resource pack has. */
    @Nullable
    Part part(Identifier id) {
        return models.apply(id);
    }

    /** The float model of {@code kind}; the classic for a kind no resource pack has drawn. */
    @Nullable
    Part floatModel(String kind) {
        Hung hung = floats.get(kind);
        return hung != null ? hung.model() : floatModel;
    }

    /** The lowest point of {@link #floatModel(String)}, in its own pixels. */
    float floatBottom(String kind) {
        Hung hung = floats.get(kind);
        return hung != null ? hung.bottom() : floatBottom;
    }

    @Nullable
    Part hook(@Nullable String name) {
        return name == null ? null : hooks.get(name);
    }

    @Nullable
    Part bait(@Nullable Item item) {
        return item == null ? null : baits.get(item);
    }

    /** The spoon of {@code metal}; null for none or one no resource pack has drawn. */
    @Nullable
    Part spoon(@Nullable String metal) {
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
        Part body = models.apply(look.skin() == null ? RodAssets.body(look.material()) : RodAssets.skin(look.skin()));
        if (body == null && look.skin() != null) {
            // A skin no resource pack has: the blank under it.
            body = models.apply(RodAssets.body(look.material()));
        }
        if (body == null) {
            return null;
        }
        Part display = models.apply(RodAssets.DISPLAY);
        ItemTransforms transforms = display != null ? display.transforms() : body.transforms();
        QuadSet quads = parts(body, look, true);
        // The same rod without its crank, for while the crank turns and is drawn apart (CastMotion).
        Part crank = look.reel() != null ? models.apply(RodAssets.crank(look.reel())) : null;
        QuadSet still = crank != null ? parts(body, look, false) : quads;
        return new ComposedRod(look.material(), look.cast(), quads, still, crank, transforms, body.particle());
    }

    private QuadSet parts(Part body, Look look, boolean crank) {
        QuadSet quads = new QuadSet().add(body, QuadSet::plain);
        if (look.reel() != null) {
            // The guides come with the reel: a rod without one has its line tied to the tip.
            quads.add(models.apply(RodAssets.GUIDES), QuadSet::plain);
            quads.add(models.apply(RodAssets.reel(look.reel())), QuadSet::plain);
            if (crank) {
                quads.add(models.apply(RodAssets.crank(look.reel())), QuadSet::plain);
            }
            if (look.line()) {
                Part coil = models.apply(RodAssets.coil(look.reel()));
                quads.add(coil != null ? coil : models.apply(RodAssets.COIL), QuadSet.colour(RodTints.LINE));
            }
        }
        return quads;
    }

    /**
     * What a composed rod is made of: the blank's material, its skin (null for a bare one), the reel on it (null for none), whether line is wound on that reel,
     * and whether it is cast (then nothing dangles from its tip).
     */
    record Look(RodMaterial material, @Nullable String skin, @Nullable String reel, boolean line, boolean cast) {
    }

    /** A model hung on the line, with its lowest point in its own pixels. */
    private record Hung(Part model, float bottom) {
    }

    /** The lowest y of a model's quads, in pixels. */
    private static float lowest(Part model) {
        float lowest = Float.MAX_VALUE;
        for (BakedQuad quad : model.quads()) {
            for (int i = 0; i < 4; i++) {
                lowest = Math.min(lowest, quad.position(i).y() * 16.0F);
            }
        }
        return lowest == Float.MAX_VALUE ? 4.0F : lowest;
    }
}
