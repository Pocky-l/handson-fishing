package com.pockyl.handson_fishing.angler;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every fish our rod catches in this game and where it lives: the journal's catalogue. Vanilla's four and Aquaculture's (its loot
 * table's biome checks, written out here), then Tide's and Starcatcher's fish of the water read from their data (synced to every
 * client, so the client's book agrees with the server), then any fish a data pack gives weights to or the fishing table holds
 * ({@link FishTraits#listed}). Also the
 * tackle and level each kind wants, worked out from its weights.
 */
public final class FishGuide {
    /** Where a kind is caught, as Aquaculture's loot table puts it (Tide's and Starcatcher's places mapped onto it); each with an icon. */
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
        /** Cave waters: Tide's and Starcatcher's underground fish (none of vanilla's or Aquaculture's). */
        UNDERGROUND(Items.POINTED_DRIPSTONE),
        /** Lava, fished with a lava-proof hook: Tide's, Starcatcher's and Lava Fishing's lava fish. */
        LAVA(Items.LAVA_BUCKET),
        /**
         * Sky and void, fished in the air on a hook or float that hangs there over a drop (Tide's void hook, Starcatcher's cloud
         * bobber): Tide's void fish, Starcatcher's fish of the air.
         */
        VOID(Items.ENDER_PEARL);

        private final Item icon;

        Habitat(Item icon) {
            this.icon = icon;
        }

        public Item icon() {
            return icon;
        }

        /** The habitat of this name in lower case, as data files write it; null for none. */
        @Nullable
        public static Habitat byName(String name) {
            for (Habitat habitat : values()) {
                if (habitat.name().toLowerCase(Locale.ROOT).equals(name)) {
                    return habitat;
                }
            }
            return null;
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

    /** The book as last read, and the data it was read from (Tide's and Starcatcher's are replaced on each reload and login). */
    private static volatile Catalogue catalogue;

    private record Catalogue(@Nullable Object tide, @Nullable Object starcatcher, Object data, List<Item> kinds, Map<Item, Entry> entries) {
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
            Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(id));
            if (item != null && item != Items.AIR) {
                kinds.add(item);
            }
        }
        return kinds;
    }

    /** Whether the kind is one of vanilla's or Aquaculture's. */
    public static boolean gateKind(Item kind) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(kind);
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

    /** Tags were read again (a reload, or the server's sent at login): Starcatcher's fish are chosen by {@code #minecraft:fishes}. */
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        catalogue = null;
    }

    private static Catalogue catalogue() {
        Object tide = Tide.journalSource();
        Object starcatcher = Starcatcher.journalSource();
        Object data = FishTraits.version();
        Catalogue known = catalogue;
        if (known != null && known.tide() == tide && known.starcatcher() == starcatcher && known.data() == data) {
            return known;
        }
        Map<Item, Entry> entries = new LinkedHashMap<>();
        for (Item kind : gateKinds()) {
            entries.put(kind, new Entry(kind, HABITATS.get(BuiltInRegistries.ITEM.getKey(kind).toString())));
        }
        for (Entry entry : Tide.journal()) {
            entries.putIfAbsent(entry.kind(), entry);
        }
        for (Entry entry : Starcatcher.journal()) {
            entries.putIfAbsent(entry.kind(), entry);
        }
        // Fish a data file names, ours or a pack's, and those of the fishing table.
        FishTraits.listed().entrySet().stream().filter(listed -> !entries.containsKey(listed.getKey()))
                .sorted(Comparator.comparing(listed -> String.valueOf(BuiltInRegistries.ITEM.getKey(listed.getKey()))))
                .forEach(listed -> entries.put(listed.getKey(), new Entry(listed.getKey(), listed.getValue().habitat(),
                        listed.getValue().place().isEmpty() ? List.of() : List.of(listed.getValue().place()), List.of())));
        known = new Catalogue(tide, starcatcher, data, List.copyOf(entries.keySet()), Map.copyOf(entries));
        catalogue = known;
        return known;
    }

    /**
     * The place named by another mod's words for it (Tide's journal location and group, Starcatcher's biomes and heights), as one
     * of ours: the void first, then lava, then caves, then the special biomes, then sea or fresh water; any water when nothing says.
     */
    public static Habitat habitatOf(String words) {
        String w = words.toLowerCase(Locale.ROOT);
        if (has(w, "location.void", " void")) {
            return Habitat.VOID;
        }
        if (has(w, "lava")) {
            return Habitat.LAVA;
        }
        if (has(w, "underground", "cave", "dripstone", "deep_dark", "deepslate")) {
            return Habitat.UNDERGROUND;
        }
        if (has(w, "mushroom")) {
            return Habitat.MUSHROOM;
        }
        if (has(w, "jungle", "bamboo")) {
            return Habitat.JUNGLE;
        }
        if (has(w, "swamp", "mangrove")) {
            return Habitat.SWAMP;
        }
        if (has(w, "desert", "arid", "badlands", "savanna")) {
            return Habitat.DRY;
        }
        boolean sea = has(w, "ocean", "saltwater", "sea", "coast", "beach", "shipwreck", "monument");
        if (sea && has(w, "frozen", "cold")) {
            return Habitat.COLD_SEA;
        }
        if (sea) {
            return Habitat.SEA;
        }
        if (has(w, "river", "lake", "freshwater", "cherry", "forest", "plains", "mountain", "frozen", "ice")) {
            return Habitat.FRESH;
        }
        return Habitat.ANY;
    }

    private static boolean has(String words, String... any) {
        for (String word : any) {
            if (words.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The hours a fish comes at, as one word ({@code null}: any hour): {@code covered} tells whether a time of day (ticks, 0 the
     * sunrise) is one of them, read at each hour's middle. Night and day want most of theirs and little of the other; twilight
     * both ends of the day without noon or midnight; midnight and noon only hours around them; any other mix "some hours".
     */
    @Nullable
    public static String hoursOf(java.util.function.LongPredicate covered) {
        boolean[] hour = new boolean[24];
        int all = 0;
        for (int h = 0; h < 24; h++) {
            hour[h] = covered.test(h * 1000L + 500L);
            all += hour[h] ? 1 : 0;
        }
        if (all >= 22) {
            return null;
        }
        double day = share(hour, 1, 10);
        double night = share(hour, 13, 22);
        if (night >= 0.8D && day <= 0.3D) {
            return "night";
        }
        if (day >= 0.8D && night <= 0.3D) {
            return "day";
        }
        boolean dusk = share(hour, 11, 13) >= 0.6D;
        boolean dawn = hour[23] || hour[0];
        if (dusk && dawn && share(hour, 4, 8) <= 0.2D && share(hour, 17, 20) <= 0.25D) {
            return "twilight";
        }
        if (share(hour, 16, 20) * 5 >= all) {
            return "midnight";
        }
        if (share(hour, 4, 8) * 5 >= all) {
            return "noon";
        }
        return "hours";
    }

    private static double share(boolean[] hour, int from, int to) {
        int in = 0;
        for (int h = from; h <= to; h++) {
            in += hour[h] ? 1 : 0;
        }
        return (double) in / (to - from + 1);
    }

    /** The moon a fish comes under, as one word: Minecraft's phase 0 is the full moon, 4 the new one. */
    @Nullable
    public static String moonOf(List<Integer> phases) {
        if (phases.isEmpty() || phases.size() >= 8) {
            return null;
        }
        if (phases.size() == 1 && phases.get(0) == 0) {
            return "full_moon";
        }
        if (phases.size() == 1 && phases.get(0) == 4) {
            return "new_moon";
        }
        return "moons";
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
        return LiveFish.ownType(fish.getItem())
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
