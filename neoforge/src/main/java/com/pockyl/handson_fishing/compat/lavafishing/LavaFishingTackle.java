package com.pockyl.handson_fishing.compat.lavafishing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lava Fishing's rods retired and its hooks as parts of our rod, known by id and by Aquaculture's hook names (no class of Lava
 * Fishing's is touched: it needs none, its hooks are Aquaculture's and come through {@code compat/aquaculture}). Every one of its
 * hooks fishes lava ({@link TackleTable#LAVA}, added where Aquaculture says so); here are their stats in our balance
 * ({@code lava-fishing.md}) and the hook models made for them.
 */
public final class LavaFishingTackle {
    public static final String NS = "lavafishing";

    /** Its two rods, Aquaculture rods: obsidian as our iron blank, netherite as our diamond one (as Tide's netherite rod). */
    private static final Map<String, RodMaterial> RODS = rods("obsidian_fishing_rod", RodMaterial.IRON,
            "netherite_fishing_rod", RodMaterial.DIAMOND);

    /** Its hooks by Aquaculture's hook name: what each gives besides lava (a hook model of the same name draws each). */
    private static final Map<String, TackleTable.Part> HOOKS = Map.of(
            // The plain lava hooks.
            "obsidian", TackleTable.Part.NONE,
            "hydrothermal", TackleTable.Part.NONE,
            // Its 15% of two fish comes through Aquaculture's own chance; ours shows it.
            "double_obsidian", new TackleTable.Part(Map.of(), List.of(TackleTable.DOUBLE)),
            // Its own +1 luck; the glow is seen by the fish too.
            "glowstone", part(Stat.LUCK, 1, Stat.STEALTH, -1),
            // Clear and sharp: every touch felt, hardly seen; heavy crystal flies shorter.
            "quartz", part(Stat.SENSITIVITY, 1, Stat.STEALTH, 1, Stat.CAST, -1),
            // Its long strike window comes from Aquaculture's hook; soul sand holds fish back a little.
            "soul_sand", part(Stat.SENSITIVITY, 1, Stat.BITE, -1),
            // Aquaculture's note at the take.
            "obsidian_note", new TackleTable.Part(Map.of(), List.of(TackleTable.NOTE)));

    /** The hook models made for its hooks, {@code item/rod/hook/<name>}. */
    public static final List<String> HOOK_MODELS = List.copyOf(HOOKS.keySet().stream().sorted().toList());

    private LavaFishingTackle() {
    }

    /** Its retired rods by item id, each with its material (they need not exist: Lava Fishing may be absent). */
    public static Map<ResourceLocation, RodMaterial> rods() {
        Map<ResourceLocation, RodMaterial> rods = new LinkedHashMap<>();
        RODS.forEach((path, material) -> rods.put(ResourceLocation.fromNamespaceAndPath(NS, path), material));
        return rods;
    }

    /** What one of its hooks gives besides lava, by Aquaculture's hook name; null for any other. */
    @Nullable
    public static TackleTable.Part hookPart(String name) {
        return HOOKS.get(name);
    }

    /** Leaves out every recipe that makes one of its retired rods (its crafting and smithing); returns how many. */
    public static int dropRecipes(Map<ResourceLocation, JsonElement> recipes) {
        Map<ResourceLocation, RodMaterial> retired = rods();
        int dropped = 0;
        for (Iterator<JsonElement> it = recipes.values().iterator(); it.hasNext(); ) {
            ResourceLocation result = result(it.next());
            if (result != null && retired.containsKey(result)) {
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

    private static TackleTable.Part part(Object... pairs) {
        EnumMap<Stat, Integer> map = new EnumMap<>(Stat.class);
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Stat) pairs[i], (Integer) pairs[i + 1]);
        }
        return new TackleTable.Part(java.util.Collections.unmodifiableMap(map), List.of());
    }

    private static Map<String, RodMaterial> rods(Object... pairs) {
        Map<String, RodMaterial> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (RodMaterial) pairs[i + 1]);
        }
        return map;
    }
}
