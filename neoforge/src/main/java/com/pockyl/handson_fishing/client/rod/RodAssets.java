package com.pockyl.handson_fishing.client.rod;

import net.minecraft.resources.Identifier;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.lavafishing.LavaFishingTackle;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherTackle;
import com.pockyl.handson_fishing.compat.stardew.StardewTackle;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.RodSkins;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** The model ids the rod's look is made of; what each must contain is fixed in the mod's asset contract. */
public final class RodAssets {
    static final Identifier GUIDES = HandsOnFishing.id("item/rod/guides/wire");
    static final Identifier COIL = HandsOnFishing.id("item/rod/reel/coil");
    /** A line tied to the tip, shown see-through in the rod's scene where a line goes on a rod without a reel. */
    static final Identifier KNOT = HandsOnFishing.id("item/rod/line/knot");
    static final Identifier DISPLAY = HandsOnFishing.id("item/rod/display");
    /**
     * The hooks drawn, by {@link com.pockyl.handson_fishing.rod.HookKind#name}: ours (bone; iron and gold share Aquaculture's), then
     * Aquaculture's, then those made for Starcatcher's hooks and Lava Fishing's.
     */
    public static final List<String> HOOKS = Stream.of(List.of("bone", "iron", "gold", "diamond", "light", "heavy", "double", "redstone",
            "note", "nether_star"), StarcatcherTackle.HOOK_MODELS, LavaFishingTackle.HOOK_MODELS)
            .flatMap(List::stream).toList();
    /** The reels drawn: ours and those of later phases, each with its crank. */
    public static final List<String> REELS = List.of("wooden", "copper", "exposed_copper", "weathered_copper", "oxidized_copper", "iron",
            "golden", "prismarine", "neptunium");
    /**
     * The floats drawn: Aquaculture's bobber (and any other bobber) as the classic, then ours by kind, then those for Starcatcher's and
     * Stardew Fishing's.
     */
    public static final List<String> FLOATS = Stream.of(List.of(FloatItem.DEFAULT_KIND, "quill", "cork", "glow", "duck", "toadstool",
            "puffer"), StarcatcherTackle.FLOAT_MODELS, StardewTackle.FLOAT_MODELS).flatMap(List::stream).toList();
    /** Where the line leaves a reel other than at the top of the default drum, in the rod frame (the art's notes). */
    private static final Map<String, Vector3fc> REEL_EXITS = Map.of(
            "wooden", new Vector3f(8, 11.5F, 4), "copper", new Vector3f(8, 11.5F, 4), "exposed_copper", new Vector3f(8, 11.5F, 4),
            "weathered_copper", new Vector3f(8, 11.5F, 4), "oxidized_copper", new Vector3f(8, 11.5F, 4),
            "golden", new Vector3f(8, 11.5F, 4), "prismarine", new Vector3f(8, 11.5F, 4),
            "iron", new Vector3f(8, 13.5F, 5.5F), "neptunium", new Vector3f(8, 13.5F, 5.5F));
    /** The middle of the crank's knob on each reel with the crank at rest, in the rod frame: where a tracked hand (VR) holds it. */
    private static final Map<String, Vector3fc> KNOBS = Map.of(
            "wooden", new Vector3f(5, 12, 4), "iron", new Vector3f(5, 10, 2), "golden", new Vector3f(4.5F, 10, 1.5F),
            "copper", new Vector3f(4, 10, 2), "exposed_copper", new Vector3f(4, 10, 2), "weathered_copper", new Vector3f(4, 10, 2),
            "oxidized_copper", new Vector3f(4, 10, 2), "prismarine", new Vector3f(5, 10, 2), "neptunium", new Vector3f(5.5F, 10, 1.5F));
    private static final Vector3fc KNOB = new Vector3f(5, 10, 2);
    private static final Vector3fc REEL_EXIT = new Vector3f(RodLayout.LINE_PATH[0][0], RodLayout.LINE_PATH[0][1], RodLayout.LINE_PATH[0][2]);
    /** Aquaculture's baits, by item id path (Starcatcher's worms are drawn as the worm). */
    static final List<String> BAITS = List.of("worm", "leech", "minnow");
    /** The spoons drawn, by metal (the spoon item {@code <metal>_spoon}). */
    public static final List<String> SPOONS = List.of("iron", "copper", "golden");

    private RodAssets() {
    }

    static Identifier body(RodMaterial material) {
        return HandsOnFishing.id("item/rod/body/" + material.modelName());
    }

    /** The body a blank wears in a skin ({@link RodSkins}): the wooden one's shape on a sheet of its own. */
    static Identifier skin(String name) {
        return HandsOnFishing.id("item/rod/body/skin/" + name);
    }

    public static Identifier reel(String kind) {
        return HandsOnFishing.id("item/rod/reel/" + kind);
    }

    /** The line wound on the reel of {@code kind}, sized to its drum; {@link #COIL} where a reel has none of its own. */
    static Identifier coil(String kind) {
        return HandsOnFishing.id("item/rod/reel/" + kind + "_coil");
    }

    public static Identifier crank(String kind) {
        return HandsOnFishing.id("item/rod/reel/" + kind + "_crank");
    }

    /** The float model of a kind ({@code FloatItem.kindOf}); an unknown kind is the classic. */
    public static Identifier floatModel(String kind) {
        return HandsOnFishing.id("item/rod/float/" + (FLOATS.contains(kind) ? kind : FloatItem.DEFAULT_KIND));
    }

    /** Where the line leaves the reel of {@code kind}, in the rod frame; a waxed or weathered copper reel as its stage's. */
    static Vector3fc reelExit(String kind) {
        return REEL_EXITS.getOrDefault(kind, REEL_EXIT);
    }

    /** The knob of the crank of the reel of {@code kind}, as its model has it. */
    public static Vector3fc knob(String kind) {
        return KNOBS.getOrDefault(kind, KNOB);
    }

    public static Identifier hook(String name) {
        return HandsOnFishing.id("item/rod/hook/" + name);
    }

    static Identifier bait(String name) {
        return HandsOnFishing.id("item/rod/bait/" + name);
    }

    /** A spoon's model by its metal: the line ties at its ring, the attach point; the blade and the hook hang under it. */
    public static Identifier spoon(String metal) {
        return HandsOnFishing.id("item/rod/lure/" + metal + "_spoon");
    }

    /**
     * Every model a ghost of the rod's scene may show (a part drawn faintly at its empty place, {@code RodBehavior}). Diegesis loads by
     * itself only the scene models under {@code models/diegesis/}: these are named to it, or the scene draws the missing model.
     */
    public static List<Identifier> ghosts() {
        List<Identifier> ids = new ArrayList<>(List.of(COIL, KNOT));
        for (String kind : REELS) {
            ids.add(reel(kind));
            ids.add(crank(kind));
        }
        HOOKS.forEach(name -> ids.add(hook(name)));
        FLOATS.forEach(kind -> ids.add(floatModel(kind)));
        SPOONS.forEach(metal -> ids.add(spoon(metal)));
        return ids;
    }

    /** Every model the look may use; those a resource pack does not have are left out. */
    static List<Identifier> all() {
        List<Identifier> ids = new ArrayList<>(List.of(GUIDES, COIL, KNOT, DISPLAY));
        FLOATS.forEach(kind -> ids.add(floatModel(kind)));
        for (RodMaterial material : RodMaterial.values()) {
            ids.add(body(material));
        }
        RodSkins.names().forEach(name -> ids.add(skin(name)));
        for (String kind : REELS) {
            ids.add(reel(kind));
            ids.add(crank(kind));
            ids.add(coil(kind));
        }
        HOOKS.forEach(name -> ids.add(hook(name)));
        BAITS.forEach(name -> ids.add(bait(name)));
        SPOONS.forEach(metal -> ids.add(spoon(metal)));
        return ids;
    }
}
