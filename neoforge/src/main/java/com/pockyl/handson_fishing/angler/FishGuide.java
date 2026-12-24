package com.pockyl.handson_fishing.angler;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.event.TagsUpdatedEvent;


import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every fish our rod catches in this game and where it lives: the journal's catalogue. Vanilla's four and Aquaculture's (its loot
 * table's biome checks, written out here), then any fish a data pack gives weights to ({@link FishTraits}, synced to every
 * client, so the client's book agrees with the server). Also the
 * tackle and level each kind wants, worked out from its weights.
 */
public final class FishGuide {
    /** Where a kind is caught, as Aquaculture's loot table puts it; each with an icon. */
    public enum Habitat {
        ANY(Items.WATER_BUCKET),
        FRESH(Items.SUGAR_CANE),
        COLD_SEA(Items.ICE),
        COOL_SEA(Items.SEAGRASS),
        SEA(Items.KELP),
        DRY(Items.DEAD_BUSH),
        JUNGLE(Items.JUNGLE_SAPLING),
        SWAMP(Items.LILY_PAD),
        MUSHROOM(Items.RED_MUSHROOM),
        /** Cave waters: underground fish another mod adds (none of vanilla's or Aquaculture's). */
        UNDERGROUND(Items.POINTED_DRIPSTONE),
        /** Lava, fished with a lava-proof hook: lava fish another mod adds. */
        LAVA(Items.LAVA_BUCKET);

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

    /**
     * A kind in the book: where it lives, the place in its own mod's words when it has them (translation keys, joined), and when it
     * comes ({@code journal.handson_fishing.when.<word>}: day, night, twilight, midnight, noon, hours, rain, storm, clear,
     * full_moon, new_moon, moons).
     */
    public record Entry(Item kind, Habitat habitat, List<String> places, List<String> when) {
        public Entry(Item kind, Habitat habitat) {
            this(kind, habitat, List.of(), List.of());
        }
    }

    /** Vanilla's and Aquaculture's kinds: the book's own, by which the level gates are measured. */
    private static final Map<String, Habitat> HABITATS = new LinkedHashMap<>();

    /** The book as last read, and the weight data it was read from (replaced on each reload and login). */
    private static volatile Catalogue catalogue;

    private record Catalogue(Object data, List<Item> kinds, Map<Item, Entry> entries) {
    }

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

    /** Every kind in the book, as items: vanilla's, then each fishing mod's that is installed. */
    public static List<Item> kinds() {
        return catalogue().kinds();
    }

    /** Every kind in the book with where it lives. */
    public static Map<Item, Entry> entries() {
        return catalogue().entries();
    }

    /** What the book was read from: a new object whenever it changed (the journal rebuilds its pages then). */
    public static Object version() {
        return catalogue();
    }

    /** Vanilla's kinds and Aquaculture's (when installed): the kinds the level gates are measured by. */
    public static List<Item> gateKinds() {
        List<Item> kinds = new ArrayList<>();
        for (String id : HABITATS.keySet()) {
            Item item = BuiltInRegistries.ITEM.getValue(Identifier.tryParse(id));
            if (item != null && item != Items.AIR) {
                kinds.add(item);
            }
        }
        return kinds;
    }

    /** Whether the kind is one of vanilla's or Aquaculture's. */
    public static boolean gateKind(Item kind) {
        Identifier id = BuiltInRegistries.ITEM.getKey(kind);
        return id != null && HABITATS.containsKey(id.toString());
    }

    /** Whether the journal lists this kind. */
    public static boolean listed(Item kind) {
        return entries().containsKey(kind);
    }

    public static Habitat habitat(Item kind) {
        Entry entry = entries().get(kind);
        return entry == null ? Habitat.ANY : entry.habitat();
    }

    /** The entry of a kind; for one the book does not list (another mod's fish caught all the same), of any water. */
    public static Entry entry(Item kind) {
        Entry entry = entries().get(kind);
        return entry == null ? new Entry(kind, Habitat.ANY) : entry;
    }

    /** Tags were read again (a reload, or the server's sent at login): the book is read again with them. */
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        catalogue = null;
    }

    private static Catalogue catalogue() {
        Object data = FishTraits.all();
        Catalogue known = catalogue;
        if (known != null && known.data() == data) {
            return known;
        }
        Map<Item, Entry> entries = new LinkedHashMap<>();
        for (Item kind : gateKinds()) {
            entries.put(kind, new Entry(kind, HABITATS.get(BuiltInRegistries.ITEM.getKey(kind).toString())));
        }
        // Fish a data pack gives weights to: a pack names the fish its loot brings to the hook.
        FishTraits.all().keySet().stream().filter(kind -> !entries.containsKey(kind))
                .sorted(Comparator.comparing(kind -> String.valueOf(BuiltInRegistries.ITEM.getKey(kind))))
                .forEach(kind -> entries.put(kind, new Entry(kind, Habitat.ANY)));
        known = new Catalogue(data, List.copyOf(entries.keySet()), Map.copyOf(entries));
        catalogue = known;
        return known;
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

    /**
     * What a caught fish is called: its creature's name, "Cod" and not the food's "Raw Cod", when there is a creature by the item's id
     * and it has a name. Else the item's (Starcatcher's fish all swim as one creature, and many mods' as none); a stack named by a
     * player keeps that name.
     */
    public static Component name(ItemStack fish) {
        if (fish.has(DataComponents.CUSTOM_NAME)) {
            return fish.getHoverName();
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(BuiltInRegistries.ITEM.getKey(fish.getItem()))
                .filter(type -> Language.getInstance().has(type.getDescriptionId()))
                .map(EntityType::getDescription).orElseGet(fish::getHoverName);
    }

    public static Component name(Item kind) {
        return name(new ItemStack(kind));
    }

    /** A stack of the kind, for icons. */
    public static ItemStack stack(Item kind) {
        return new ItemStack(kind);
    }
}
