package com.pockyl.handson_fishing.angler;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The fish that vanilla's fishing table gives in this game, with the tables it draws from: a data pack or a mod that adds a fish
 * there has it in the journal with no word to us. The biomes an entry asks for say its water ({@link FishGuide#habitatOf}). What a
 * mod's code swaps in after the roll (a loot modifier) is not in the table: those fish are named by {@link FishTraits}' data.
 */
final class TableFish {
    private final MinecraftServer server;
    private final DynamicOps<JsonElement> ops;
    private final Set<ResourceKey<LootTable>> seen = new HashSet<>();
    /** The words for each fish's places; empty when it is given anywhere. */
    private final Map<Item, String> places = new HashMap<>();

    private TableFish(MinecraftServer server) {
        this.server = server;
        this.ops = server.reloadableRegistries().get().createSerializationContext(JsonOps.INSTANCE);
    }

    static Map<Item, FishGuide.Habitat> read(MinecraftServer server) {
        TableFish found = new TableFish(server);
        found.table(BuiltInLootTables.FISHING, "");
        Map<Item, FishGuide.Habitat> habitats = new HashMap<>();
        found.places.forEach((kind, words) -> habitats.put(kind, FishGuide.habitatOf(words)));
        return habitats;
    }

    private void table(ResourceKey<LootTable> id, String place) {
        if (!seen.add(id)) {
            return;
        }
        try {
            pools(LootTable.DIRECT_CODEC.encodeStart(ops, server.reloadableRegistries().getLootTable(id)).getOrThrow().getAsJsonObject(), place);
        } catch (RuntimeException e) {
            // Another mod's entry or condition that does not write itself down: the fish of this table are in the book once caught.
            HandsOnFishing.LOGGER.debug("The fish of the loot table {} could not be read", id, e);
        }
    }

    private void pools(JsonObject table, String place) {
        for (JsonElement pool : GsonHelper.getAsJsonArray(table, "pools", new JsonArray())) {
            entries(pool.getAsJsonObject(), "entries", place + biomes(pool.getAsJsonObject(), "conditions"));
        }
    }

    private void entries(JsonObject holder, String key, String place) {
        for (JsonElement element : GsonHelper.getAsJsonArray(holder, key, new JsonArray())) {
            JsonObject entry = element.getAsJsonObject();
            String here = place + biomes(entry, "conditions");
            ResourceLocation name = ResourceLocation.tryParse(GsonHelper.getAsString(entry, "name", ""));
            switch (GsonHelper.getAsString(entry, "type", "")) {
                case "minecraft:item" -> BuiltInRegistries.ITEM.getOptional(name).ifPresent(kind -> fish(kind, here));
                case "minecraft:tag" -> BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, name))
                        .forEach(kind -> fish(kind.value(), here));
                case "minecraft:loot_table" -> {
                    // By its id, or written out in place.
                    JsonElement nested = entry.get("value");
                    if (nested.isJsonObject()) {
                        pools(nested.getAsJsonObject(), here);
                    } else {
                        table(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(nested.getAsString())), here);
                    }
                }
                default -> entries(entry, "children", here);
            }
        }
    }

    private void fish(Item kind, String place) {
        if (FishTraits.isFish(new ItemStack(kind))) {
            places.merge(kind, place, (one, other) -> one.isEmpty() || other.isEmpty() ? "" : one + other);
        }
    }

    /** The biomes asked for, each after a space; what is asked not to be is no place. */
    private static String biomes(JsonObject holder, String key) {
        StringBuilder words = new StringBuilder();
        for (JsonElement element : GsonHelper.getAsJsonArray(holder, key, new JsonArray())) {
            JsonObject condition = element.getAsJsonObject();
            switch (GsonHelper.getAsString(condition, "condition", "")) {
                case "minecraft:location_check" -> {
                    // One biome, a tag of them, or a list.
                    JsonElement asked = GsonHelper.getAsJsonObject(condition, "predicate", new JsonObject()).get("biomes");
                    if (asked != null) {
                        for (JsonElement biome : asked.isJsonArray() ? asked.getAsJsonArray() : List.of(asked)) {
                            words.append(' ').append(biome.getAsString().substring(biome.getAsString().indexOf(':') + 1));
                        }
                    }
                }
                case "minecraft:any_of", "minecraft:all_of" -> words.append(biomes(condition, "terms"));
                default -> {
                }
            }
        }
        return words.toString();
    }
}
