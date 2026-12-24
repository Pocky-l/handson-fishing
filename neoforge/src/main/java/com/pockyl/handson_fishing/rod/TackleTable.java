package com.pockyl.handson_fishing.rod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.LavaFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.StardewFishing;
import com.pockyl.handson_fishing.compat.hybridaquatic.HybridAquaticTackle;
import com.pockyl.handson_fishing.compat.tide.TideTackle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What each part gives a rod, in points of {@link Stat}: every part but the plain ones has its plus, and all but the
 * dearest a minus too. Kept in code, not in a data pack, so
 * that a client's tooltips always agree with the server.
 */
public final class TackleTable {
    /** What one part gives: points by stat, and what it does that no number says (translation keys). */
    public record Part(Map<Stat, Integer> points, List<String> features) {
        public static final Part NONE = new Part(Map.of(), List.of());

        public int get(Stat stat) {
            return points.getOrDefault(stat, 0);
        }

        public boolean isEmpty() {
            return points.isEmpty() && features.isEmpty();
        }
    }

    /** A glow line or float: seen in the dark. */
    public static final String GLOWS = feature("glows");
    /** Aquaculture's double hook: now and then two of the catch. */
    public static final String DOUBLE = feature("double");
    /** Aquaculture's note hook: its note sounds at the take. */
    public static final String NOTE = feature("note");
    /**
     * A lava-proof hook: the float rides lava too ({@code tackle/LavaRoll}). Aquaculture's hooks whose fluids hold lava (Lava
     * Fishing's), Tide's lavaproof hook, Starcatcher's amethyst hook.
     */
    public static final String LAVA = feature("lava");
    /**
     * A part that holds the line's end up in the air: cast out over a drop it hangs there, and what lives in the air comes to it
     * ({@code tackle/WaterSurface}, clouds). Starcatcher's cloud bobber, for its fish of the sky and the void, and Tide's void
     * hook, for its fish of the void.
     */
    public static final String AIR = feature("air");
    /** A spoon: a long cast, bites only while it moves; only predators take it; a loose one goes on a reel's line only. */
    public static final String SPOON = feature("spoon");
    public static final String PREDATORS = feature("predators");
    public static final String NEEDS_REEL = feature("needs_reel");
    /** A template that dresses the blank ({@link RodSkins}): said on the loose template only. */
    public static final String SKIN = feature("skin");

    private TackleTable() {
    }

    /**
     * The blank: its strength (its own number, not points over a plain rod) and its feel. A ladder: the crafted wooden blank is
     * the plainest and weakest, iron (power) and gold (finesse) a step up each their own way, then diamond, then neptunium.
     */
    public static Part blank(RodMaterial material) {
        return switch (material) {
            // The crafted blank: plain in everything, holds small and middling fish.
            case WOODEN -> part(Stat.STRENGTH, 2);
            // Soft and light: kind to the hands, every touch felt, casts a little further; no stronger than wood.
            case GOLD -> part(Stat.STRENGTH, 2, Stat.COMFORT, 2, Stat.SENSITIVITY, 2, Stat.CAST, 1);
            // Strong and stiff, casts further; heavy in the hands.
            case IRON -> part(Stat.STRENGTH, 3, Stat.CAST, 1, Stat.COMFORT, -1);
            // Everything gold and iron are, and stronger.
            case DIAMOND -> part(Stat.STRENGTH, 4, Stat.SENSITIVITY, 2, Stat.CAST, 2, Stat.COMFORT, 2);
            // The best of all, at its price.
            case NEPTUNIUM -> part(Stat.STRENGTH, 5, Stat.SENSITIVITY, 2, Stat.CAST, 3, Stat.COMFORT, 2, Stat.STEALTH, 1);
        };
    }

    /** The reel by its models' name ({@code copper}); null: no reel, the line tied to the tip (a pole). */
    public static Part reel(@Nullable String kind) {
        if (kind == null) {
            // A pole: light and simple, but the line has no drag to give and the rod holds less.
            return part(Stat.STRENGTH, -1, Stat.COMFORT, 1);
        }
        return switch (kind) {
            // Fast, a firmer drag, rattly.
            case "copper", "exposed_copper", "weathered_copper", "oxidized_copper" -> part(Stat.RETRIEVE, 2, Stat.DRAG, 1, Stat.COMFORT, -1);
            // A heavy drag for big fish; slow and heavy.
            case "iron" -> part(Stat.DRAG, 2, Stat.RETRIEVE, -1, Stat.COMFORT, -1);
            // Silky and quick, with a soft drag.
            case "golden" -> part(Stat.COMFORT, 2, Stat.RETRIEVE, 1, Stat.DRAG, -1);
            // A firmer drag, and the sea's colour fish do not mind.
            case "prismarine" -> part(Stat.DRAG, 1, Stat.STEALTH, 1);
            // The best reel there is.
            case "neptunium" -> part(Stat.DRAG, 3, Stat.RETRIEVE, 2, Stat.COMFORT, 1);
            // The wooden reel, and any other: the plain one.
            default -> Part.NONE;
        };
    }

    /** A line by its style; string, Aquaculture's line and any other are the plain one. */
    public static Part line(ItemStack line) {
        if (line.isEmpty()) {
            return Part.NONE;
        }
        Part tide = TideTackle.line(line.getItem());
        if (tide != null) {
            return tide;
        }
        return switch (LineItem.styleOf(line)) {
            // Thin: fish come sooner and trust it, but it holds less.
            case SILK -> part(Stat.BITE, 1, Stat.STEALTH, 1, Stat.STRENGTH, -1);
            // Holds more and stretches not at all (every touch felt, every pull hard); fish see it.
            case BRAIDED -> part(Stat.STRENGTH, 1, Stat.SENSITIVITY, 1, Stat.STEALTH, -1, Stat.COMFORT, -1);
            // Draws fish to its light, and seen by them.
            case GLOW -> new Part(points(Stat.BITE, 1, Stat.STEALTH, -1), List.of(GLOWS));
            case PLAIN -> Part.NONE;
        };
    }

    /** A float by its kind; Aquaculture's bobber (and any other) is the plain one. */
    public static Part bobber(ItemStack bobber) {
        if (bobber.isEmpty()) {
            return Part.NONE;
        }
        Part tide = TideTackle.bobber(bobber.getItem());
        if (tide != null) {
            return tide;
        }
        Part starcatcher = Starcatcher.bobberPart(bobber);
        if (starcatcher != null) {
            return starcatcher;
        }
        Part stardew = StardewFishing.bobberPart(bobber.getItem());
        if (stardew != null) {
            return stardew;
        }
        return switch (FloatItem.kindOf(bobber)) {
            // Slim: every nibble shows, fish do not notice it; too light to cast far.
            case "quill" -> part(Stat.SENSITIVITY, 2, Stat.STEALTH, 1, Stat.CAST, -1);
            // Heavy, flies far; fat, so a nibble hardly moves it.
            case "cork" -> part(Stat.CAST, 2, Stat.SENSITIVITY, -1);
            // Seen at night by the angler; by the fish too.
            case "glow" -> new Part(points(Stat.SENSITIVITY, 1, Stat.STEALTH, -1), List.of(GLOWS));
            // A lucky duck, not a shy one.
            case "duck" -> part(Stat.LUCK, 1, Stat.STEALTH, -1);
            // Its smell brings fish sooner; the cap hides small nibbles.
            case "toadstool" -> part(Stat.BITE, 1, Stat.SENSITIVITY, -1);
            // Big fish come to look at it; the rest are wary.
            case "puffer" -> part(Stat.TROPHY, 1, Stat.STEALTH, -1);
            default -> Part.NONE;
        };
    }

    /** A hook, ours or Aquaculture's, by its name: what Aquaculture's already do (luck, two fish, lava), and our stats. */
    public static Part hook(ItemStack hook) {
        HookKind kind = Tackle.hook(hook);
        if (kind.isNone()) {
            return Part.NONE;
        }
        Part part = byName(kind);
        if (Aquaculture.lavaHook(hook) && !part.features().contains(LAVA)) {
            // Aquaculture's hooks for lava (Lava Fishing's, any addon's): the float rides lava with them.
            List<String> features = new java.util.ArrayList<>(part.features());
            features.add(0, LAVA);
            part = new Part(part.points(), List.copyOf(features));
        }
        return part;
    }

    private static Part byName(HookKind kind) {
        return switch (kind.name()) {
            // Carved from a bone for the first rod: thick, fish feel it.
            case "bone" -> part(Stat.STEALTH, -1);
            // The plain hook.
            case "iron" -> Part.NONE;
            // Fine and sharp: fish feel it less, and a touch hooks.
            case "diamond" -> part(Stat.STEALTH, 1, Stat.SENSITIVITY, 1);
            case "gold" -> part(Stat.LUCK, 1);
            // Flies far; fish hardly feel it.
            case "light" -> part(Stat.CAST, 2, Stat.STEALTH, 1);
            // Goes down fast and short to where the big fish are.
            case "heavy" -> part(Stat.TROPHY, 1, Stat.CAST, -2);
            case "double" -> new Part(Map.of(), List.of(DOUBLE));
            // A long moment to strike.
            case "redstone" -> part(Stat.SENSITIVITY, 3);
            case "note" -> new Part(Map.of(), List.of(NOTE));
            // Aquaculture's own hook for water: its luck (it never fished lava).
            case "nether_star" -> part(Stat.LUCK, 1);
            default -> {
                Part tide = TideTackle.hookPart(kind.name());
                Part lavaFishing = LavaFishing.hookPart(kind.name());
                Part hybridAquatic = HybridAquaticTackle.hookPart(kind.name());
                yield tide != null ? tide : lavaFishing != null ? lavaFishing : hybridAquatic != null ? hybridAquatic
                        : orNone(Starcatcher.hookPart(kind.name()));
            }
        };
    }

    /**
     * A bait by id: vanilla's food of the tag {@code handson_fishing:baits}, and Aquaculture's (its own effect, a quicker bite and
     * so many uses, stays as it is). Bread and any other bait are the plain one.
     */
    public static Part bait(ItemStack bait) {
        if (!Tackle.isBait(bait)) {
            return Part.NONE;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(bait.getItem());
        if (id == null) {
            return Part.NONE;
        }
        Part tide = TideTackle.bait(bait.getItem());
        if (tide != null) {
            return tide;
        }
        Part starcatcher = Starcatcher.baitPart(bait);
        if (starcatcher != null) {
            return starcatcher;
        }
        return switch (id.toString()) {
            // Every fish likes a worm, and a spider's eye.
            case "aquaculture:worm", "minecraft:spider_eye" -> part(Stat.BITE, 1);
            // It wriggles on (a leech), it bursts sweet (a berry): the takes are firm.
            case "aquaculture:leech", "minecraft:sweet_berries" -> part(Stat.SENSITIVITY, 1);
            // A live fish or a lump of meat for the big ones; small ones leave it.
            case "aquaculture:minnow", "minecraft:rotten_flesh" -> part(Stat.TROPHY, 1, Stat.BITE, -1);
            // It glows under the water: fish come to it, and the shy ones see the hook.
            case "minecraft:glow_berries" -> part(Stat.BITE, 1, Stat.SENSITIVITY, 1, Stat.STEALTH, -1);
            default -> Part.NONE;
        };
    }

    /**
     * A spoon by its metal: it casts further than any float (the lure's own, not a stat), catches only while reeled, only
     * predators. With one on, the float's, the hook's and the bait's points leave the rod's sum.
     */
    public static Part spoon(ItemStack spoon) {
        String metal = SpoonItem.metalOf(spoon);
        if (metal == null) {
            return Part.NONE;
        }
        List<String> features = List.of(SPOON, PREDATORS);
        return switch (metal) {
            // Heavy and plain: it flies furthest.
            case "iron" -> new Part(points(Stat.CAST, 2), features);
            // It flashes red under the water: fish come to it sooner, and see the line behind it.
            case "copper" -> new Part(points(Stat.BITE, 1, Stat.STEALTH, -1), features);
            // Gold draws the lucky and the big; soft and light, it flies a little shorter.
            case "golden" -> new Part(points(Stat.LUCK, 1, Stat.TROPHY, 1, Stat.CAST, -1), features);
            default -> new Part(Map.of(), features);
        };
    }

    /** What a loose part gives wherever it goes (a reel item, a line, a float, a hook, a bait, a spoon, a skin's template); empty for anything else. */
    public static Part of(ItemStack stack) {
        if (stack.isEmpty()) {
            return Part.NONE;
        }
        if (stack.getItem() instanceof SpoonItem) {
            return spoon(stack);
        }
        if (stack.is(FishingItems.REELS)) {
            return reel(reelKind(stack));
        }
        if (Tackle.isHook(stack)) {
            return hook(stack);
        }
        if (Tackle.isBait(stack)) {
            return bait(stack);
        }
        if (Tackle.isLine(stack)) {
            return line(stack);
        }
        if (Tackle.isBobber(stack)) {
            return bobber(stack);
        }
        return RodSkins.part(RodSkins.of(stack));
    }

    /** The reel models' name of a reel item: {@code handson_fishing:copper_reel} is {@code copper}. */
    public static String reelKind(ItemStack reel) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(reel.getItem());
        String path = id == null ? "" : id.getPath();
        return path.endsWith("_reel") ? path.substring(0, path.length() - "_reel".length()) : path;
    }

    private static Part orNone(@Nullable Part part) {
        return part == null ? Part.NONE : part;
    }

    private static String feature(String name) {
        return "feature." + HandsOnFishing.MOD_ID + "." + name;
    }

    private static Part part(Object... pairs) {
        return new Part(points(pairs), List.of());
    }

    private static Map<Stat, Integer> points(Object... pairs) {
        EnumMap<Stat, Integer> map = new EnumMap<>(Stat.class);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Stat) pairs[i], (Integer) pairs[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(map);
    }
}
