package com.pockyl.handson_fishing.compat.tide;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Tide's rods retired and its tackle as parts of our rod, each known by its item id (no Tide class is touched here, so this
 * runs without Tide too). Its rods become our blanks of the nearest material (in loot, in tabs and recipe viewers, the look of
 * one still in an old world); its hooks, lines, bobbers and baits go on our slots, each drawn as the object its item shows (a
 * part model made for it in our style; ours where it is the same thing: the iron hook, the duck, our line in its colour) and
 * given our stats in our balance ({@code tackle-balance.md}). The lavaproof hook fishes lava on our rod ({@code lava-fishing.md});
 * the void hook is retired with the rods: our float needs a surface to ride.
 */
public final class TideTackle {
    private static final String NS = "tide";
    /** Tide's fiery hook: warms the water as Tide reads it, so warm-water fish come in cold places. */
    public static final String WARMS = feature("warms");
    /** Tide's permafrost hook: cools the water, so cold-water fish come in warm places. */
    public static final String COOLS = feature("cools");
    /** Tide's twilight hook: fish of the day come by night and those of the night by day. */
    public static final String TWILIGHT = feature("twilight");

    /** The hook models made for Tide's hooks. */
    public static final HookKind FIERY = plain("tide_fiery");
    public static final HookKind PERMAFROST = plain("tide_permafrost");
    public static final HookKind TWILIGHT_HOOK = plain("tide_twilight");
    public static final HookKind LAVAPROOF = plain("tide_lavaproof");
    public static final HookKind VOID = plain("tide_void");
    /** The float model made for Tide's sixteen dyed bobbers: its white bobber with the band in the dye's colour. */
    public static final String DYED = "tide_bobber";
    /** The float model made for Tide's apple bobbers, painted in the apple's colour. */
    public static final String APPLE = "tide_apple";
    /** The bait model made for Tide's baits: a lump of its bait on the hook's bend. */
    public static final String BAIT_MODEL = "tide_bait";
    /** The bait models made for Tide's baits, {@code item/rod/bait/<name>}: the plain lump, and one in the colour of each special tin. */
    public static final List<String> BAIT_MODELS = List.of(BAIT_MODEL, "tide_lucky", "tide_magnetic", "tide_incandescent", "tide_abyss");

    /** The hook models made for Tide's hooks, {@code item/rod/hook/<name>}. */
    public static final List<String> HOOK_MODELS = List.of(FIERY.name(), PERMAFROST.name(), TWILIGHT_HOOK.name(), LAVAPROOF.name(), VOID.name());
    /**
     * Tide's bobbers made of a material, each drawn with a float model of its own look ({@code item/rod/float/tide_<name>}): the
     * round ones as its block of that material, amethyst and echo as a shard, feather, chorus and lichen as a body with a sprig
     * on top, the pearl as an open shell holding it.
     */
    private static final List<String> OWN_LOOK = List.of("iron", "golden", "diamond", "netherite", "heart", "nautilus", "grassy",
            "amethyst", "echo", "feather", "chorus", "lichen", "pearl");
    /** The float models made for Tide's bobbers, {@code item/rod/float/<kind>}. */
    public static final List<String> FLOAT_MODELS = Stream.concat(Stream.of(DYED, APPLE),
            OWN_LOOK.stream().map(name -> NS + "_" + name)).toList();

    /** Tide's rods, retired, each as our blank of the nearest material. */
    private static final Map<String, RodMaterial> RODS = orderedMap(
            "stone_fishing_rod", RodMaterial.WOODEN,
            "honeycomb_fishing_rod", RodMaterial.WOODEN,
            "iron_fishing_rod", RodMaterial.IRON,
            "village_fishing_rod", RodMaterial.IRON,
            "prismarine_fishing_rod", RodMaterial.IRON,
            "blazing_fishing_rod", RodMaterial.IRON,
            "golden_fishing_rod", RodMaterial.GOLD,
            "crystal_fishing_rod", RodMaterial.GOLD,
            "sunflower_fishing_rod", RodMaterial.GOLD,
            "midas_fishing_rod", RodMaterial.GOLD,
            "diamond_fishing_rod", RodMaterial.DIAMOND,
            "echo_fishing_rod", RodMaterial.DIAMOND,
            "netherite_fishing_rod", RodMaterial.DIAMOND);
    /** What only Tide's rods used, retired with them: its angling table, where its rods took their line, hook and bobber. */
    private static final List<String> RETIRED_TACKLE = List.of("angling_table");

    private record Hook(HookKind kind, TackleTable.Part part) {
    }

    private record Bobber(String kind, int color, TackleTable.Part part) {
    }

    private static final Map<String, Hook> HOOKS = Map.of(
            // Its plain hook of iron nuggets: our iron hook, plain.
            "fishing_hook", new Hook(HookKind.IRON, TackleTable.Part.NONE),
            // What they did to Tide's fishing they do to ours: the water read warmer, colder, or the hours turned round.
            "fiery_hook", new Hook(FIERY, features(WARMS)),
            "permafrost_hook", new Hook(PERMAFROST, features(COOLS)),
            "twilight_hook", new Hook(TWILIGHT_HOOK, features(TWILIGHT)),
            // Gold and obsidian: our float rides lava with it.
            "lavaproof_hook", new Hook(LAVAPROOF, features(TackleTable.LAVA)),
            // Ender pearl and obsidian: it holds itself up over a drop, and the void's fish come to it.
            "void_hook", new Hook(VOID, features(TackleTable.AIR)));

    /** Tide's lines: their colours as Tide draws them ({@code data/tide/rod_accessories}), and our stats. */
    private static final Map<String, Integer> LINE_COLORS = Map.of(
            "fishing_line", 0xD6D6D6, "copper_line", 0xCC6E2B, "iron_line", 0x6B6B68, "golden_line", 0xFDF55F, "diamond_line", 0x87D3FF);
    private static final Map<String, TackleTable.Part> LINES = Map.of(
            // Its plain line: as string.
            "fishing_line", TackleTable.Part.NONE,
            // A wire carries every touch to the hand, and glints in the water.
            "copper_line", part(Stat.SENSITIVITY, 1, Stat.STEALTH, -1),
            // Holds more, and fish see it.
            "iron_line", part(Stat.STRENGTH, 1, Stat.STEALTH, -1),
            // Tide's own +1 luck; soft gold holds less.
            "golden_line", part(Stat.LUCK, 1, Stat.STRENGTH, -1),
            // The dearest line: strong and every touch felt.
            "diamond_line", part(Stat.STRENGTH, 1, Stat.SENSITIVITY, 1));

    private static final Map<String, Bobber> BOBBERS = bobbers();

    /** Every bait of Tide's waits as a worm; the special ones say what Tide made them for in our stats. */
    private static final Map<String, TackleTable.Part> BAITS = Map.of(
            "bait", part(Stat.BITE, 1),
            // Tide's lucky bait: luck.
            "lucky_bait", part(Stat.LUCK, 1),
            // Tide's magnetic bait pulls up crates: luck, and fish mind it.
            "magnetic_bait", part(Stat.LUCK, 1, Stat.BITE, -1),
            // It glows: fish come to it, and the shy ones see the hook.
            "incandescent_bait", part(Stat.BITE, 1, Stat.SENSITIVITY, 1, Stat.STEALTH, -1),
            // From the deep: the big ones take it, small ones leave it.
            "abyss_bait", part(Stat.TROPHY, 1, Stat.BITE, -1));

    private TideTackle() {
    }

    private static Map<String, Bobber> bobbers() {
        Map<String, Bobber> bobbers = new HashMap<>();
        // The sixteen dyed bobbers: Tide's white bobber with the band in the dye's colour, plain.
        for (DyeColor dye : DyeColor.values()) {
            bobbers.put(dye.getName() + "_bobber", new Bobber(DYED, DyeRamps.dyeColor(dye), TackleTable.Part.NONE));
        }
        // The duck is our duck: the same rubber duck.
        bobbers.put("duck_bobber", new Bobber("duck", DyeRamps.dyeColor(DyeColor.YELLOW), part(Stat.LUCK, 1, Stat.STEALTH, -1)));
        // The apples: our apple float. Its smell brings fish, and its red is seen; gold is lucky and heavy; the enchanted one both.
        bobbers.put("apple_bobber", new Bobber(APPLE, 0xC8302A, part(Stat.BITE, 1, Stat.STEALTH, -1)));
        bobbers.put("golden_apple_bobber", new Bobber(APPLE, 0xF5C62E, part(Stat.LUCK, 1, Stat.CAST, -1)));
        bobbers.put("enchanted_golden_apple_bobber", new Bobber(APPLE, 0xF7D85A, part(Stat.LUCK, 1, Stat.BITE, 1)));
        // The rest each drawn as itself (OWN_LOOK); the colour stands for it where a colour is shown.
        own(bobbers, "feather", 0xF2F2F2, part(Stat.SENSITIVITY, 2, Stat.STEALTH, 1, Stat.CAST, -1));
        own(bobbers, "iron", 0xD8D8D8, part(Stat.CAST, 2, Stat.STEALTH, -1));
        own(bobbers, "golden", 0xF5C62E, part(Stat.LUCK, 1, Stat.SENSITIVITY, -1));
        own(bobbers, "diamond", 0x5DE8DA, part(Stat.CAST, 1, Stat.SENSITIVITY, 1, Stat.STEALTH, -1));
        own(bobbers, "netherite", 0x4A3F44, part(Stat.CAST, 2, Stat.SENSITIVITY, 1));
        own(bobbers, "amethyst", 0xA77BD8, part(Stat.SENSITIVITY, 2, Stat.STEALTH, -1));
        own(bobbers, "echo", 0x16505E, part(Stat.SENSITIVITY, 2, Stat.CAST, -1));
        own(bobbers, "heart", 0x2A8FB8, part(Stat.TROPHY, 1, Stat.SENSITIVITY, -1));
        own(bobbers, "nautilus", 0xE0C2B2, part(Stat.TROPHY, 1, Stat.CAST, -1));
        own(bobbers, "pearl", 0x48B5A5, part(Stat.STEALTH, 2, Stat.SENSITIVITY, -1));
        own(bobbers, "grassy", 0x6AAA3A, part(Stat.STEALTH, 1, Stat.CAST, -1));
        own(bobbers, "lichen", 0x9AA58C, part(Stat.STEALTH, 1, Stat.SENSITIVITY, -1));
        own(bobbers, "chorus", 0x8E6A9E, part(Stat.CAST, 2, Stat.STEALTH, -1));
        return Map.copyOf(bobbers);
    }

    /** Tide's {@code <name>_bobber}, drawn with our float model {@code tide_<name>}. */
    private static void own(Map<String, Bobber> bobbers, String name, int color, TackleTable.Part part) {
        bobbers.put(name + "_bobber", new Bobber(NS + "_" + name, color, part));
    }

    /** Tide's bobbers by item id path (they need not exist: Tide may be absent). */
    public static Set<String> bobberPaths() {
        return BOBBERS.keySet();
    }

    /** The material of a retired Tide rod; null for any other item. */
    @Nullable
    public static RodMaterial rod(Item item) {
        return RODS.get(path(item));
    }

    /** Tide's retired rods by item id, each with its material (they need not exist: Tide may be absent). */
    public static Map<ResourceLocation, RodMaterial> rods() {
        Map<ResourceLocation, RodMaterial> rods = new LinkedHashMap<>();
        RODS.forEach((path, material) -> rods.put(id(path), material));
        return rods;
    }

    /** Tide's tackle retired with its rods, by item id. */
    public static List<ResourceLocation> retiredTackle() {
        return RETIRED_TACKLE.stream().map(TideTackle::id).toList();
    }

    /**
     * Leaves out every recipe that makes one of Tide's retired rods or hooks (its crafting and smithing, any other mod's too), from
     * the recipes as they are read; returns how many.
     */
    public static int dropRecipes(Map<ResourceLocation, JsonElement> recipes) {
        Set<ResourceLocation> retired = new HashSet<>(rods().keySet());
        retired.addAll(retiredTackle());
        int dropped = 0;
        for (Iterator<JsonElement> it = recipes.values().iterator(); it.hasNext(); ) {
            ResourceLocation result = result(it.next());
            if (result != null && retired.contains(result)) {
                it.remove();
                dropped++;
            }
        }
        return dropped;
    }

    /** The item a recipe's JSON makes, null when it names none. */
    @Nullable
    private static ResourceLocation result(JsonElement json) {
        if (!json.isJsonObject() || !json.getAsJsonObject().has("result")) {
            return null;
        }
        JsonElement result = json.getAsJsonObject().get("result");
        String id = null;
        if (result.isJsonPrimitive()) {
            id = result.getAsString();
        } else if (result.isJsonObject()) {
            JsonObject object = result.getAsJsonObject();
            // 1.21.1 names a recipe's result "id"; older packs "item".
            String key = object.has("id") ? "id" : "item";
            id = object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : null;
        }
        return id == null ? null : ResourceLocation.tryParse(id);
    }

    /** Tide's hook this item is, null for any other. */
    @Nullable
    public static HookKind hook(Item item) {
        Hook hook = HOOKS.get(path(item));
        return hook == null ? null : hook.kind();
    }

    /** What one of the hook models made for Tide's hooks gives; null for any other name. */
    @Nullable
    public static TackleTable.Part hookPart(String name) {
        for (Hook hook : HOOKS.values()) {
            if (hook.kind().name().equals(name) && name.startsWith(NS)) {
                return hook.part();
            }
        }
        return null;
    }

    /** The colour of a line of Tide's as Tide draws it; {@code otherwise} for any other item. */
    public static int lineColor(Item item, int otherwise) {
        return LINE_COLORS.getOrDefault(path(item), otherwise);
    }

    /** What a line of Tide's gives; null for any other item. */
    @Nullable
    public static TackleTable.Part line(Item item) {
        return LINES.get(path(item));
    }

    /** The float model a bobber of Tide's is drawn with; null for any other item. */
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

    /** What a bobber of Tide's gives; null for any other item. */
    @Nullable
    public static TackleTable.Part bobber(Item item) {
        Bobber bobber = BOBBERS.get(path(item));
        return bobber == null ? null : bobber.part();
    }

    /** What a bait of Tide's gives; null for any other item. */
    @Nullable
    public static TackleTable.Part bait(Item item) {
        return BAITS.get(path(item));
    }

    /** Tide's baits drawn with the bait model {@code model} (those that exist): each as what is in its tin, the plain bait the lump. */
    public static List<Item> baitsDrawnAs(String model) {
        return BAITS.keySet().stream().sorted().filter(path -> baitModel(path).equals(model)).map(TideTackle::id)
                .filter(BuiltInRegistries.ITEM::containsKey).map(BuiltInRegistries.ITEM::get).toList();
    }

    /** The bait model a bait of Tide's is drawn with, by its item id path: {@code tide_<name>} for {@code <name>_bait}. */
    public static String baitModel(String path) {
        String own = NS + "_" + path.replace("_bait", "");
        return BAIT_MODELS.contains(own) ? own : BAIT_MODEL;
    }

    /** How much warmer (or colder) the fiery and permafrost hooks make the water as Tide reads it: Tide's own 0.25. */
    public static float temperatureShift(Item hook) {
        String path = path(hook);
        return path.equals("fiery_hook") ? 0.25F : path.equals("permafrost_hook") ? -0.25F : 0.0F;
    }

    /** Whether this hook turns the fish's hours round (Tide's twilight hook). */
    public static boolean twilight(Item hook) {
        return path(hook).equals("twilight_hook");
    }

    /** The item's path when it is Tide's, "" for any other. */
    private static String path(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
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

    private static TackleTable.Part features(String... features) {
        return new TackleTable.Part(Map.of(), List.of(features));
    }

    private static TackleTable.Part part(Object... pairs) {
        EnumMap<Stat, Integer> map = new EnumMap<>(Stat.class);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Stat) pairs[i], (Integer) pairs[i + 1]);
        }
        return new TackleTable.Part(Collections.unmodifiableMap(map), List.of());
    }

    private static Map<String, RodMaterial> orderedMap(Object... pairs) {
        Map<String, RodMaterial> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (RodMaterial) pairs[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }
}
