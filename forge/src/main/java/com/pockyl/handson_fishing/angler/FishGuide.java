package com.pockyl.handson_fishing.angler;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every fish our rods catch and where it lives, read off Aquaculture's fishing loot table (its biome checks) and vanilla's: the
 * journal's catalogue, and the tackle and level each kind wants, worked out from its weights.
 */
public final class FishGuide {
    /** Where a kind is caught, as Aquaculture's loot table puts it; each with an icon for the journal. */
    public enum Habitat {
        ANY(Items.WATER_BUCKET),
        FRESH(Items.SUGAR_CANE),
        COLD_SEA(Items.ICE),
        COOL_SEA(Items.SEAGRASS),
        SEA(Items.KELP),
        DRY(Items.DEAD_BUSH),
        JUNGLE(Items.JUNGLE_SAPLING),
        SWAMP(Items.LILY_PAD),
        MUSHROOM(Items.RED_MUSHROOM);

        private final Item icon;

        Habitat(Item icon) {
            this.icon = icon;
        }

        public Item icon() {
            return icon;
        }

        public String key() {
            return "habitat.handson_fishing." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final Map<String, Habitat> HABITATS = new LinkedHashMap<>();

    static {
        put(Habitat.ANY, "minecraft", "cod", "salmon", "pufferfish", "tropical_fish");
        put(Habitat.COLD_SEA, "aquaculture", "atlantic_cod", "blackfish", "pacific_halibut", "pink_salmon", "pollock", "rainbow_trout");
        put(Habitat.COOL_SEA, "aquaculture", "atlantic_halibut", "atlantic_herring");
        put(Habitat.DRY, "aquaculture", "bayad", "boulti", "capitaine", "synodontis");
        put(Habitat.FRESH, "aquaculture", "smallmouth_bass", "bluegill", "brown_trout", "carp", "catfish", "gar", "minnow", "muskellunge",
                "perch");
        put(Habitat.JUNGLE, "aquaculture", "arapaima", "arrau_turtle", "piranha", "tambaqui");
        put(Habitat.MUSHROOM, "aquaculture", "brown_shrooma", "red_shrooma");
        put(Habitat.SEA, "aquaculture", "jellyfish", "red_grouper", "tuna");
        put(Habitat.SWAMP, "aquaculture", "leech", "box_turtle");
    }

    private FishGuide() {
    }

    private static void put(Habitat habitat, String namespace, String... paths) {
        for (String path : paths) {
            HABITATS.put(namespace + ":" + path, habitat);
        }
    }

    /** Every kind there is, as items (those whose mod is missing left out). */
    public static List<Item> kinds() {
        List<Item> kinds = new ArrayList<>();
        for (String id : HABITATS.keySet()) {
            Item item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
            if (item != null && item != Items.AIR) {
                kinds.add(item);
            }
        }
        return kinds;
    }

    /** Whether the journal lists this kind. */
    public static boolean listed(Item kind) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(kind);
        return id != null && HABITATS.containsKey(id.toString());
    }

    public static Habitat habitat(Item kind) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(kind);
        return id == null ? Habitat.ANY : HABITATS.getOrDefault(id.toString(), Habitat.ANY);
    }

    /** The power of a big fish of the kind (four fifths of its largest): what a rod must hold for it. */
    public static int bigPower(Item kind) {
        double weight = Catches.maxWeight(kind) * 0.8D;
        return weight < 1.5D ? 1 : weight < 6.0D ? 2 : weight < 25.0D ? 3 : weight < 100.0D ? 4 : 5;
    }

    /** The strength a rod needs to hold the kind's big fish: one under their power, at least a wooden rod's. */
    public static int strengthFor(Item kind) {
        return Math.max(2, bigPower(kind) - 1);
    }

    /** The level the kind starts to come at: the big kinds keep away from a beginner. */
    public static int levelFor(Item kind) {
        double min = Catches.minWeight(kind);
        for (int level = 1; level <= AnglerProgress.MAX_LEVEL; level++) {
            if (AnglerProgress.comes(min, level)) {
                return level;
            }
        }
        return AnglerProgress.MAX_LEVEL;
    }

    /** A stack of the kind, for icons. */
    public static ItemStack stack(Item kind) {
        return new ItemStack(kind);
    }
}
