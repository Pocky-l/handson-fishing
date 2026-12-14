package com.pockyl.handson_fishing.compat.starcatcher;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Starcatcher's tackle as parts of our rod: its hooks on the hook slot, its bobbers on the float slot, its baits on the bait slot.
 * Each is known by its item id (no Starcatcher class is touched here), drawn as the object its item shows (a hook that is
 * plainly one of ours as ours; every bobber and every other hook with a model of its own made after its item) and given our stats in our balance ({@code tackle-balance.md}): what its
 * minigame modifier meant, said in our stats. Its minigame is gone with its rods; what reads the catch (new kinds, any hour and
 * weather) is done in our roll ({@link StarcatcherBridge#pool}).
 */
public final class StarcatcherTackle {
    private static final String NS = "starcatcher";
    /** A hook or bait that brings the kinds not yet in the angler's guide sooner (Starcatcher's "new catch increase"). */
    public static final String NEW_KINDS = feature("new_kinds");
    /** A bait that brings the fish of any hour and any weather (Starcatcher's meteorological bait). */
    public static final String ANY_WEATHER = feature("any_weather");
    /** The chance of a second catch with the split hook: as Aquaculture's double hook. */
    private static final double SPLIT_DOUBLE = 0.1D;

    /** A hook: its kind (the model it is drawn with; a name of ours counts as our hook) and what a hook of its own gives. */
    private record Hook(HookKind kind, TackleTable.Part part) {
    }

    /** A bobber: its own float model, the colour of its tint indices (white: it has none), and what it gives. */
    private record Bobber(String kind, int color, TackleTable.Part part) {
    }

    /** A bait: the model it is drawn with on the hook (null: not drawn, as vanilla's baits), what it gives, the new-kind bonus. */
    private record Bait(@Nullable String model, TackleTable.Part part, int newKinds) {
    }

    private static final Map<String, Hook> HOOKS = Map.ofEntries(
            // Its plain iron hook and the one made of vanilla's rod: drawn and counted as our iron hook, plain.
            Map.entry("hook", new Hook(HookKind.IRON, TackleTable.Part.NONE)),
            Map.entry("vanilla_hook", new Hook(HookKind.IRON, TackleTable.Part.NONE)),
            // Its wooden hook, which its rods come with on this line: drawn and counted as our first hook, the bone one, plain.
            Map.entry("wood_hook", new Hook(HookKind.BONE, TackleTable.Part.NONE)),
            // A golden catch more often there: drawn and counted as our gold hook (luck).
            Map.entry("gold_hook", new Hook(HookKind.GOLD, TackleTable.Part.NONE)),
            // Its heavy hook: drawn and counted as ours, deep and short.
            Map.entry("heavy_hook", new Hook(plain("heavy"), TackleTable.Part.NONE)),
            // A second fish on a good catch there: two of the catch now and then, drawn and counted as the double hook.
            Map.entry("split_hook", new Hook(new HookKind("double", SPLIT_DOUBLE, 0, 0, null), TackleTable.Part.NONE)),
            // Copper: bright and quick to set when new (its faster handle), hidden by its patina as it weathers.
            Map.entry("copper_hook", new Hook(plain("starcatcher_copper"), part(Stat.SENSITIVITY, 2, Stat.STEALTH, -1))),
            Map.entry("exposed_copper_hook", new Hook(plain("starcatcher_exposed_copper"), part(Stat.SENSITIVITY, 1))),
            Map.entry("weathered_copper_hook", new Hook(plain("starcatcher_weathered_copper"), part(Stat.STEALTH, 1))),
            Map.entry("oxidised_copper_hook", new Hook(plain("starcatcher_oxidized_copper"), part(Stat.STEALTH, 2, Stat.SENSITIVITY, -1))),
            // A crystal rings at every touch; heavy and blunt in the air. It fishes lava, as in Starcatcher.
            Map.entry("amethyst_hook", new Hook(plain("starcatcher_amethyst"), new TackleTable.Part(points(Stat.SENSITIVITY, 2, Stat.CAST, -1),
                    List.of(TackleTable.LAVA)))),
            // It shines (its treasure on hits): lucky, and the fish see it.
            Map.entry("shiny_hook", new Hook(plain("starcatcher_shiny"), part(Stat.LUCK, 1, Stat.STEALTH, -1))),
            // Moss hides it and finds old things in the weed (its treasure on a perfect catch); soft, it dulls a nibble.
            Map.entry("mossy_hook", new Hook(plain("starcatcher_mossy"), part(Stat.LUCK, 1, Stat.STEALTH, 1, Stat.SENSITIVITY, -1))),
            // A blunt stone: fish come slower (its longer wait), but it forgives (its progress never decays).
            Map.entry("stone_hook", new Hook(plain("starcatcher_stone"), part(Stat.COMFORT, 2, Stat.BITE, -1))),
            // Echo shards call the kinds the angler has not caught yet.
            Map.entry("echoing_hook", new Hook(plain("starcatcher_echoing"), new TackleTable.Part(Map.of(), List.of(NEW_KINDS)))),
            // Clear as ice and feels the cold touch; fish come slower to it.
            Map.entry("frozen_hook", new Hook(plain("starcatcher_frozen"), part(Stat.STEALTH, 1, Stat.SENSITIVITY, 1, Stat.BITE, -1))),
            // A rough old hook big fish swallow (its weaker fish); a nibble hardly shows on it.
            Map.entry("rusty_hook", new Hook(plain("starcatcher_rusty"), part(Stat.TROPHY, 1, Stat.SENSITIVITY, -1))));

    private static final Map<String, Bobber> BOBBERS = Map.ofEntries(
            // Each drawn as its item looks (round on a stick, a spindle, a berry...), in its own colours: never one of our floats.
            // Its plain bobber and vanilla's: a red-and-white ball and a dark red patchwork ball, plain.
            Map.entry("bobber", new Bobber("starcatcher_bobber", 0xFFFFFF, TackleTable.Part.NONE)),
            Map.entry("vanilla_bobber", new Bobber("starcatcher_vanilla", 0xFFFFFF, TackleTable.Part.NONE)),
            // Long and still on the water (its wider sweet spots): every nibble clear, light to cast.
            Map.entry("steady_bobber", new Bobber("starcatcher_steady", 0xFFFFFF, part(Stat.SENSITIVITY, 1, Stat.COMFORT, 1, Stat.CAST, -1))),
            // Glass: fish hardly see it, nor does the angler.
            Map.entry("clear_bobber", new Bobber("starcatcher_clear", 0xFFFFFF, part(Stat.STEALTH, 2, Stat.SENSITIVITY, -1))),
            // Gold: lucky (its golden catches); heavy, a nibble moves it less.
            Map.entry("golden_bobber", new Bobber("starcatcher_golden", 0xFFFFFF, part(Stat.LUCK, 1, Stat.SENSITIVITY, -1))),
            // A glow berry: glows as our glow float does.
            Map.entry("glowing_bobber", new Bobber("starcatcher_glowing", 0xFFFFFF,
                    new TackleTable.Part(points(Stat.SENSITIVITY, 1, Stat.STEALTH, -1), List.of(TackleTable.GLOWS)))),
            // A ball of dripstone: flies and sinks to where big fish are; stiff to a nibble.
            Map.entry("dripstone_bobber", new Bobber("starcatcher_dripstone", 0xFFFFFF, part(Stat.CAST, 1, Stat.TROPHY, 1, Stat.SENSITIVITY, -1))),
            // A leaf on the water: fish never mind it; too light to cast far.
            Map.entry("leaf_bobber", new Bobber("starcatcher_leaf", 0xFFFFFF, part(Stat.STEALTH, 2, Stat.CAST, -2))),
            // Slime bounces off the water and springs back (its bounce back); it wobbles, hiding small nibbles.
            Map.entry("slimey_bobber", new Bobber("starcatcher_slime", 0xFFFFFF, part(Stat.CAST, 1, Stat.COMFORT, 1, Stat.SENSITIVITY, -1))),
            // A cloud puff flies far and, over a drop, hangs in the air (its no gravity): its fish of the sky and the void come
            // to it there. Fat and bright, the fish see it, a nibble hardly shows.
            Map.entry("cloud_bobber", new Bobber("starcatcher_cloud", 0xFFFFFF,
                    new TackleTable.Part(points(Stat.CAST, 3, Stat.SENSITIVITY, -1, Stat.STEALTH, -1), List.of(TackleTable.AIR)))));

    /** Every bait of its waits as a worm (its lure time): a quicker bite; what each brings is its own bait bonus in its data. */
    private static final TackleTable.Part BAIT = part(Stat.BITE, 1);
    private static final Map<String, Bait> BAITS = Map.ofEntries(
            Map.entry("worm", new Bait("worm", BAIT, 0)),
            Map.entry("almighty_worm", new Bait("worm", part(Stat.BITE, 1, Stat.TROPHY, 1), 0)),
            Map.entry("seeking_worm", new Bait("worm", new TackleTable.Part(points(Stat.BITE, 1), List.of(NEW_KINDS)), 5)),
            Map.entry("gunpowder_bait", new Bait(null, BAIT, 0)),
            Map.entry("cherry_bait", new Bait(null, BAIT, 0)),
            Map.entry("lush_bait", new Bait(null, BAIT, 0)),
            Map.entry("sculk_bait", new Bait(null, BAIT, 0)),
            Map.entry("dripstone_bait", new Bait(null, BAIT, 0)),
            Map.entry("murkwater_bait", new Bait(null, BAIT, 0)),
            Map.entry("targeted_bait", new Bait(null, BAIT, 0)),
            // Its best bait: the quickest wait.
            Map.entry("legendary_bait", new Bait(null, part(Stat.BITE, 2), 0)),
            Map.entry("meteorological_bait", new Bait(null, new TackleTable.Part(points(Stat.BITE, 1), List.of(ANY_WEATHER)), 0)));

    /** How many more times a kind not yet in the guide is put in the pool with the echoing hook on (Starcatcher's own number). */
    private static final int ECHOING_NEW_KINDS = 15;

    /** The hook models made for Starcatcher's hooks, {@code item/rod/hook/<name>}. */
    public static final List<String> HOOK_MODELS = HOOKS.values().stream().map(hook -> hook.kind().name())
            .filter(name -> name.startsWith(NS)).sorted().toList();
    /** The float models made for Starcatcher's bobbers, {@code item/rod/float/<kind>}. */
    public static final List<String> FLOAT_MODELS = BOBBERS.values().stream().map(Bobber::kind)
            .filter(kind -> kind.startsWith(NS)).sorted().toList();

    private StarcatcherTackle() {
    }

    /** Whether the item is one of Starcatcher's hooks, bobbers or baits. */
    public static boolean isTackle(Item item) {
        String path = path(item);
        return HOOKS.containsKey(path) || BOBBERS.containsKey(path) || BAITS.containsKey(path);
    }

    /** Starcatcher's hook this item is, null for any other. */
    @Nullable
    public static HookKind hook(Item item) {
        Hook hook = HOOKS.get(path(item));
        return hook == null ? null : hook.kind();
    }

    /** What one of the hook models made for Starcatcher's hooks gives; null for any other name. */
    @Nullable
    public static TackleTable.Part hookPart(String name) {
        for (Hook hook : HOOKS.values()) {
            if (hook.kind().name().equals(name) && name.startsWith(NS)) {
                return hook.part();
            }
        }
        return null;
    }

    /** The float model a bobber of Starcatcher's is drawn with; null for any other item. */
    @Nullable
    public static String floatKind(Item item) {
        Bobber bobber = BOBBERS.get(path(item));
        return bobber == null ? null : bobber.kind();
    }

    /** A bobber's painted colour; {@code otherwise} for any other item. */
    public static int floatColor(Item item, int otherwise) {
        Bobber bobber = BOBBERS.get(path(item));
        return bobber == null ? otherwise : bobber.color();
    }

    /** What a bobber of Starcatcher's gives; null for any other item. */
    @Nullable
    public static TackleTable.Part bobber(Item item) {
        Bobber bobber = BOBBERS.get(path(item));
        return bobber == null ? null : bobber.part();
    }

    /** What a bait of Starcatcher's gives; null for any other item. */
    @Nullable
    public static TackleTable.Part bait(Item item) {
        Bait bait = BAITS.get(path(item));
        return bait == null ? null : bait.part();
    }

    /** What another mod's bait in its tag gives on our rod: a worm's quicker bite, as each of its own. */
    public static TackleTable.Part otherBait() {
        return BAIT;
    }

    /** The bait model a bait of Starcatcher's is drawn with on the hook; null for one not drawn and for any other item. */
    @Nullable
    public static String baitModel(Item item) {
        Bait bait = BAITS.get(path(item));
        return bait == null ? null : bait.model();
    }

    /** Starcatcher's baits drawn with our {@code model} ({@code item/rod/bait/<model>}). */
    public static List<Item> baitsDrawnAs(String model) {
        return BAITS.entrySet().stream().filter(entry -> model.equals(entry.getValue().model()))
                .map(entry -> id(entry.getKey())).filter(BuiltInRegistries.ITEM::containsKey).map(BuiltInRegistries.ITEM::get).toList();
    }

    /**
     * How many more times each kind not yet in the angler's guide goes into the pool with this hook and bait on (Starcatcher puts a
     * kind {@code increase} more times in its pool for its echoing hook and seeking worm).
     */
    public static int newKinds(Item hook, Item bait) {
        Bait onHook = BAITS.get(path(bait));
        return (path(hook).equals("echoing_hook") ? ECHOING_NEW_KINDS : 0) + (onHook == null ? 0 : onHook.newKinds());
    }

    /** Whether this bait brings fish of any hour and weather (Starcatcher's meteorological bait skips those restrictions). */
    public static boolean anyWeather(Item bait) {
        return path(bait).equals("meteorological_bait");
    }

    /** The item's path when it is Starcatcher's, "" for any other. */
    private static String path(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        return id != null && NS.equals(id.getNamespace()) ? id.getPath() : "";
    }

    @SuppressWarnings("removal")
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(NS, path);
    }

    private static HookKind plain(String name) {
        return new HookKind(name, 0.0D, 0, 0, null);
    }

    private static String feature(String name) {
        return "feature." + HandsOnFishing.MOD_ID + "." + name;
    }

    private static TackleTable.Part part(Object... pairs) {
        return new TackleTable.Part(points(pairs), List.of());
    }

    private static Map<Stat, Integer> points(Object... pairs) {
        EnumMap<Stat, Integer> map = new EnumMap<>(Stat.class);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Stat) pairs[i], (Integer) pairs[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }
}
