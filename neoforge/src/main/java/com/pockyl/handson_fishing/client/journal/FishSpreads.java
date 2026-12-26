package com.pockyl.handson_fishing.client.journal;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.core.registries.BuiltInRegistries;

import com.pockyl.diegesis.api.client.book.PageCanvas;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.registry.FishingItems;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The fish, grouped by the water they live in: an index of the waters (those where the angler stands first), then each water's
 * kinds as a grid starting on a page of its own, by the level they bite from; a kind not caught yet is its black shape. A tile
 * opens the kind's spread: the fish big with the best catch on the left, where and how on the right. Every kind our rod catches
 * in this game is here, whichever mod adds it ({@link FishGuide}), and any other fish the angler has landed.
 */
final class FishSpreads {
    private static final String JOURNAL = "journal." + HandsOnFishing.MOD_ID + ".";
    /** Tiles a page: three across, four down. */
    static final int PER_PAGE = 12;
    /** Waters a page of the index: six down (twelve on its spread; there are eleven). */
    static final int INDEX_ROWS = 6;
    static final String INDEX = "fish:index";
    private static final int COLUMNS = 3;
    private static final float TILE = 16.0F;
    private static final float PITCH = 17.0F;
    private static final float TILES_TOP = 13.0F;
    private static final float ROW_TOP = 15.0F;
    private static final float ROW_PITCH = 10.5F;
    private static final float ROW_HIGH = 10.0F;
    /** The shade of the fold on a left page, kept clear. */
    private static final float FOLD = 5.0F;
    private static final int SHAPE = 0xFF000000;
    /** A kind at least this fresh gives about all its experience; under {@link #BORED} little of it. It bites as before. */
    private static final double FRESH = 0.8D;
    private static final double BORED = 0.4D;
    private static final int STALE = 0xFFA0402A;
    private static final float FACT_SCALE = 0.5F;
    private static final int FACT_LINES = 3;
    /** Below the ribbon at the top right. */
    private static final float FACTS_TOP = 15.0F;
    /** Below this height, under a roof, the overworld's water is a cave's. */
    private static final int CAVE_BELOW = 50;

    /** One water's kinds in the grid, in order, and whether the angler stands where it is. */
    record Group(FishGuide.Habitat place, List<Item> kinds, boolean here) {
    }

    /** A page of the grid: a water's kinds from {@code first}. */
    record Run(Group group, int first) {
    }

    /** The names of the biomes there are, to tell a fish's own biome from a word for a kind of water; per world. */
    private static Object biomesOf;
    private static Set<String> biomeNames = Set.of();

    /** Each kind's facts, fitted once, and whether it lives where the angler stands: kept until the pages are built anew. */
    private static final Map<Item, FactSheet> SHEETS = new HashMap<>();
    private static final Map<Item, Boolean> LIVES_HERE = new HashMap<>();

    private FishSpreads() {
    }

    /** The pages are built anew: another record, language, place or book of fish. */
    static void forget() {
        SHEETS.clear();
        LIVES_HERE.clear();
    }

    /**
     * Every kind by water: the book's, and any other fish the angler landed (another mod's, caught all the same). Waters where the
     * angler stands first, then the rest as {@link FishGuide.Habitat} orders them; in each, by the level a kind bites from, then name.
     */
    static List<Group> groups(AnglerProgress progress) {
        Set<Item> all = new LinkedHashSet<>(FishGuide.kinds());
        for (Item kind : progress.caughtKinds()) {
            if (!all.contains(kind) && FishTraits.of(kind) != null) {
                all.add(kind);
            }
        }
        Map<FishGuide.Habitat, List<Item>> by = new EnumMap<>(FishGuide.Habitat.class);
        for (Item kind : all) {
            by.computeIfAbsent(FishGuide.entry(kind).habitat(), place -> new ArrayList<>()).add(kind);
        }
        List<Group> here = new ArrayList<>();
        List<Group> away = new ArrayList<>();
        by.forEach((place, kinds) -> {
            kinds.sort(Comparator.<Item>comparingInt(FishGuide::levelFor)
                    .thenComparing(kind -> FishGuide.name(kind).getString()));
            boolean lives = livesHere(place);
            (lives ? here : away).add(new Group(place, List.copyOf(kinds), lives));
        });
        here.addAll(away);
        return here;
    }

    /** The pages of the grid: each water from a page of its own, twelve kinds a page. */
    static List<Run> runs(List<Group> groups) {
        List<Run> runs = new ArrayList<>();
        for (Group group : groups) {
            for (int first = 0; first < group.kinds().size(); first += PER_PAGE) {
                runs.add(new Run(group, first));
            }
        }
        return runs;
    }

    /** What the grid is ordered by besides the record: the biome under the angler, and whether it stands in a cave. */
    static Object here() {
        Holder<Biome> biome = biome();
        return biome == null ? "" : biome.unwrapKey().map(Object::toString).orElse("") + (inCave() ? ":cave" : "");
    }

    /**
     * Whether {@code kind} is caught where the angler stands: in its own biome when its mod names one (Starcatcher's lush caves,
     * Tide's cherry grove), else by its water, as Aquaculture's loot table checks it.
     */
    static boolean livesHere(Item kind) {
        FishGuide.Entry entry = FishGuide.entry(kind);
        Holder<Biome> biome = biome();
        if (biome == null) {
            return false;
        }
        for (String place : entry.places()) {
            String name = place.substring(place.lastIndexOf('.') + 1);
            if (biomeNames().contains(name)) {
                return biome.unwrapKey().map(key -> key.location().getPath().equals(name)).orElse(false);
            }
        }
        return livesHere(entry.habitat());
    }

    /** Whether the water named {@code place} is where the angler stands, by the tags Aquaculture's loot table checks. */
    static boolean livesHere(FishGuide.Habitat place) {
        Holder<Biome> biome = biome();
        if (biome == null) {
            return false;
        }
        boolean sea = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH);
        return switch (place) {
            case ANY -> true;
            case COLD_SEA -> sea && biome.is(Tags.Biomes.IS_COLD);
            case COOL_SEA -> sea && !biome.is(Tags.Biomes.IS_HOT);
            case SEA -> sea;
            case DRY -> biome.is(Tags.Biomes.IS_DRY) && !biome.is(Tags.Biomes.IS_COLD);
            case JUNGLE -> biome.is(BiomeTags.IS_JUNGLE);
            case SWAMP -> biome.is(Tags.Biomes.IS_SWAMP);
            case MUSHROOM -> biome.is(Tags.Biomes.IS_MUSHROOM);
            case FRESH -> !sea && !biome.is(Tags.Biomes.IS_DESERT) && !biome.is(BiomeTags.IS_JUNGLE);
            case UNDERGROUND -> inCave();
            case LAVA -> minecraft().level != null && minecraft().level.dimension() == Level.NETHER;
            case VOID -> minecraft().level != null && minecraft().level.dimension() == Level.END;
        };
    }

    private static Minecraft minecraft() {
        return Minecraft.getInstance();
    }

    private static boolean inCave() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || minecraft.level.dimension() != Level.OVERWORLD) {
            return false;
        }
        BlockPos pos = minecraft.player.blockPosition();
        return pos.getY() < CAVE_BELOW && !minecraft.level.canSeeSky(pos);
    }

    private static Set<String> biomeNames() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return Set.of();
        }
        if (biomesOf != minecraft.level) {
            Set<String> names = new java.util.HashSet<>();
            minecraft.level.registryAccess().registryOrThrow(Registries.BIOME).keySet().forEach(id -> names.add(id.getPath()));
            biomeNames = Set.copyOf(names);
            biomesOf = minecraft.level;
        }
        return biomeNames;
    }

    private static Holder<Biome> biome() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null || minecraft.player == null ? null : minecraft.level.getBiome(minecraft.player.blockPosition());
    }

    /**
     * Where a kind lives, in its own mod's words when it has them (Tide's journal, Starcatcher's guide; a word their languages lack
     * is left out), else ours; then when it comes, when its mod says.
     */
    static MutableComponent where(Item kind) {
        FishGuide.Entry entry = FishGuide.entry(kind);
        MutableComponent text = Component.empty();
        Language language = Language.getInstance();
        for (String place : entry.places()) {
            if (language.has(place)) {
                text.append(text.getSiblings().isEmpty() ? Component.empty() : Component.literal(", "))
                        .append(Component.translatable(place));
            }
        }
        if (text.getSiblings().isEmpty()) {
            text.append(Component.translatable(entry.habitat().key()));
        }
        for (int i = 0; i < entry.when().size(); i++) {
            text.append(Component.literal(i == 0 ? "; " : ", ")).append(Component.translatable(JOURNAL + "when." + entry.when().get(i)));
        }
        return text;
    }

    /** The mod a kind comes from, by its name; null for vanilla's. */
    @org.jetbrains.annotations.Nullable
    static Component modOf(Item kind) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(kind);
        if (id == null || id.getNamespace().equals("minecraft")) {
            return null;
        }
        String name = ModList.get().getModContainerById(id.getNamespace()).map(mod -> mod.getModInfo().getDisplayName())
                .orElse(id.getNamespace());
        return Component.literal(name).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC);
    }

    static String key(Item kind) {
        return "fish:" + BuiltInRegistries.ITEM.getKey(kind);
    }

    static String gridKey(int spread) {
        return "fish:grid:" + spread;
    }

    // ---- The index ----

    /**
     * A page of the index: on the left the count of all kinds over the first waters, on the right the rest. A row: the water's
     * picture, its name, the kinds of it caught; a teal mark where the angler stands; a link to its first page.
     */
    static void index(PageCanvas canvas, List<Group> groups, int first, Map<FishGuide.Habitat, Integer> pages, int caught, int kinds,
            AnglerProgress progress) {
        float x;
        float wide;
        if (canvas.leftPage()) {
            AnglerJournal.contentsLink(canvas);
            Ink.heading(canvas, Component.translatable(JOURNAL + "fish.title", caught, kinds), 14.0F, canvas.width() - 7.0F, 4.0F, 0.7F);
            x = 5.0F;
            wide = canvas.width() - FOLD - x - 3.0F;
        } else {
            Ink.rightHeading(canvas, Component.translatable(JOURNAL + "waters"), 4.0F, 0.7F);
            x = canvas.left() + 3.0F;
            wide = canvas.width() - x - 3.0F;
        }
        for (int i = 0; i < INDEX_ROWS && first + i < groups.size(); i++) {
            Group group = groups.get(first + i);
            float y = ROW_TOP + i * ROW_PITCH;
            boolean under = canvas.hovered(x, y, wide, ROW_HIGH);
            canvas.rect(x, y, wide, ROW_HIGH, under ? Ink.GROOVE : Ink.WELL, 0);
            canvas.item(new ItemStack(group.place().icon()), x + 1.0F, y + 1.0F, 8.0F);
            if (group.here()) {
                canvas.rect(x + 8.5F, y + 0.5F, 2.0F, 2.0F, Ink.WATER, 2);
            }
            int of = progress.kindsOf(group.kinds());
            Component count = Component.literal(of + "/" + group.kinds().size())
                    .withStyle(style -> style.withColor((of == group.kinds().size() ? Ink.GOLD : Ink.SOFT) & 0xFFFFFF));
            float countWide = canvas.measure(count, 0.45F);
            canvas.text(count, x + wide - countWide - 1.5F, y + 3.2F, 0.45F);
            Component name = Component.translatable(group.place().key());
            Ink.wrapped(canvas, name, x + 11.0F, y + 1.0F, wide - 13.5F - countWide, 0.42F, 2);
            List<Component> lines = new ArrayList<>(List.of(name,
                    Component.translatable(JOURNAL + "waters.caught", of, group.kinds().size()).withStyle(ChatFormatting.GRAY)));
            if (group.here()) {
                lines.add(Component.translatable(JOURNAL + "here").withStyle(ChatFormatting.DARK_AQUA));
            }
            Slip.tip(canvas, x, y, wide, ROW_HIGH, lines);
            canvas.link(x, y, wide, ROW_HIGH, gridKey(pages.get(group.place())));
        }
    }

    // ---- The grid ----

    /**
     * One page of tiles: the water's picture and name over them with how many of its kinds are caught, then its kinds from the run's
     * first. {@code backTo}: where the corner icon of a left page leads (the index, or the contents when there is none).
     */
    static void grid(PageCanvas canvas, Run run, AnglerProgress progress, String backTo) {
        if (run == null) {
            return;
        }
        Group group = run.group();
        float x = canvas.leftPage() ? 14.0F : canvas.left() + 3.0F;
        float right = canvas.leftPage() ? canvas.width() - FOLD - 2.0F : Ink.RIBBON_LEFT;
        if (canvas.leftPage()) {
            backLink(canvas, backTo);
        }
        canvas.item(new ItemStack(group.place().icon()), x, 3.0F, 7.0F);
        int of = progress.kindsOf(group.kinds());
        Component count = Component.literal(of + "/" + group.kinds().size())
                .withStyle(style -> style.withColor((of == group.kinds().size() ? Ink.GOLD : Ink.SOFT) & 0xFFFFFF));
        float countWide = canvas.measure(count, 0.45F);
        canvas.text(count, right - countWide, 5.0F, 0.45F);
        Ink.title(canvas, Component.translatable(group.place().key()), x + 9.0F, right - countWide - 2.0F, 4.0F, 0.6F);
        float open = canvas.leftPage() ? canvas.width() - FOLD : canvas.width() - canvas.left();
        float x0 = canvas.left() + (open - (COLUMNS * PITCH - 1.0F)) / 2.0F;
        List<Item> kinds = group.kinds();
        for (int i = 0; i < PER_PAGE && run.first() + i < kinds.size(); i++) {
            Item kind = kinds.get(run.first() + i);
            tile(canvas, kind, progress.record(kind), x0 + i % COLUMNS * PITCH, TILES_TOP + i / COLUMNS * PITCH);
        }
    }

    /** The corner icon of the grid's left pages: back to the index of waters, or to the contents. */
    private static void backLink(PageCanvas canvas, String backTo) {
        if (!backTo.equals(INDEX)) {
            AnglerJournal.contentsLink(canvas);
            return;
        }
        float size = 8.0F;
        canvas.item(new ItemStack(Items.WATER_BUCKET), 3.0F, 3.0F, size);
        Slip.tip(canvas, 3.0F, 3.0F, size, size, List.of(Component.translatable(JOURNAL + "waters")));
        canvas.link(3.0F, 3.0F, size, size, INDEX);
    }

    private static void tile(PageCanvas canvas, Item kind, AnglerProgress.Record record, float x, float y) {
        boolean under = canvas.hovered(x, y, TILE, TILE);
        canvas.rect(x, y, TILE, TILE, under ? Ink.GROOVE : Ink.WELL, 0);
        ItemStack fish = new ItemStack(kind);
        if (record != null) {
            canvas.item(fish, x + 1.0F, y + 1.0F, TILE - 2.0F);
            // The best catch's stars as gold dots along the foot.
            for (int star = 0; star < Math.min(5, record.stars()); star++) {
                canvas.rect(x + 2.0F + star * 2.0F, y + TILE - 2.0F, 1.0F, 1.0F, Ink.GOLD, 2);
            }
        } else {
            canvas.silhouette(fish, x + 1.0F, y + 1.0F, TILE - 2.0F, SHAPE);
        }
        boolean here = LIVES_HERE.computeIfAbsent(kind, FishSpreads::livesHere);
        if (here) {
            canvas.rect(x + TILE - 3.0F, y + 1.0F, 2.0F, 2.0F, Ink.WATER, 2);
        }
        canvas.link(x, y, TILE, TILE, key(kind));
        if (!under) {
            // The words are put together only under the pointer, not for every tile every frame.
            return;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(FishGuide.name(kind));
        lines.add(where(kind).withStyle(ChatFormatting.GRAY));
        if (here) {
            lines.add(Component.translatable(JOURNAL + "here").withStyle(ChatFormatting.DARK_AQUA));
        }
        Component mod = modOf(kind);
        if (mod != null) {
            lines.add(mod);
        }
        Slip.tip(canvas, x, y, TILE, TILE, lines);
    }

    // ---- A kind's spread ----

    /** The fish big (its black shape until caught), its name, the best one's stars, weight and count, how fresh it is. */
    static void fishLeft(PageCanvas canvas, Item kind, AnglerProgress.Record record, int gridSpread) {
        backToGrid(canvas, gridSpread);
        float middle = canvas.middle();
        ItemStack fish = new ItemStack(kind);
        boolean caught = record != null;
        if (caught && record.best() > 0.0D) {
            double max = Catches.maxWeight(kind);
            Catches.write(fish, record.best(), max > 0.0D ? record.best() / max : 0.0D, record.stars() >= Catches.MAX_STARS);
        }
        float size = 34.0F;
        if (caught) {
            canvas.item(fish, middle - size / 2.0F, 10.0F, size);
            Slip.tip(canvas, middle - size / 2.0F, 10.0F, size, size, fish);
        } else {
            canvas.silhouette(fish, middle - size / 2.0F, 10.0F, size, SHAPE);
        }
        canvas.centred(FishGuide.name(kind), 48.0F, 0.8F);
        if (caught) {
            canvas.centred(AnglerJournal.stars(record.stars()), 57.0F, 0.75F);
            Component best = record.best() > 0.0D
                    ? Component.translatable(JOURNAL + "best", pounds(record.best()), record.count())
                    : Component.translatable(JOURNAL + "times", record.count());
            canvas.centred(best.copy().withStyle(style -> style.withColor(Ink.SOFT & 0xFFFFFF)), 65.0F, 0.5F);
            freshness(canvas, kind);
        } else {
            canvas.centred(Component.translatable(JOURNAL + "not_caught").withStyle(style -> style.withColor(Ink.SOFT & 0xFFFFFF)),
                    58.0F, 0.55F);
        }
    }

    /** Where it lives, the rod its big ones want, the level it bites from, a tip on the tackle: four pictures, each with its line. */
    static void fishRight(PageCanvas canvas, Item kind) {
        float wide = canvas.width() - factText(canvas) - 3.0F;
        int round = Ink.round();
        FactSheet sheet = SHEETS.get(kind);
        if (sheet == null || sheet.round() != round || sheet.wide() != wide) {
            sheet = factSheet(kind, wide, round);
            SHEETS.put(kind, sheet);
        }
        float y = FACTS_TOP;
        for (Fact fact : sheet.facts()) {
            y = fact(canvas, fact, y, wide, sheet.scale());
        }
    }

    /** A kind's facts and the one size they are written in: the largest at which the last line ends above the page arrow in the corner. */
    private static FactSheet factSheet(Item kind, float wide, int round) {
        FishGuide.Habitat habitat = FishGuide.entry(kind).habitat();
        int strength = FishGuide.strengthFor(kind);
        int from = FishGuide.levelFor(kind);
        int power = FishGuide.bigPower(kind);
        // A fish of the air is found only by how it is fished: over a drop, on what hangs there.
        String tip = habitat == FishGuide.Habitat.VOID ? "void" : power <= 2 ? "small" : power >= 4 ? "big" : "middle";
        MutableComponent where = where(kind);
        if (livesHere(kind)) {
            where.append(Component.literal(" ")).append(Component.translatable(JOURNAL + "here.short").withStyle(style -> style.withColor(Ink.WATER & 0xFFFFFF)));
        }
        List<Fact> facts = List.of(
                new Fact(new ItemStack(habitat.icon()), Component.translatable(JOURNAL + "where"), where),
                new Fact(rodIcon(strength), Component.translatable(JOURNAL + "rod"), Component.translatable(JOURNAL + "rod." + strength
                        + (strength >= 5 && !Aquaculture.loaded() ? "_alone" : ""))),
                new Fact(new ItemStack(Items.EXPERIENCE_BOTTLE), Component.translatable(JOURNAL + "angler"),
                        from <= 1 ? Component.translatable(JOURNAL + "level.any") : Component.translatable(JOURNAL + "level.from", from)),
                new Fact(tipIcon(tip), Component.translatable(JOURNAL + "tip"), Component.translatable(JOURNAL + "tip." + tip)));
        float scale = FACT_SCALE;
        while (scale > Ink.LEAST && factsEnd(facts, wide, scale) > Ink.ARROWS_TOP) {
            scale -= Ink.SMALLER;
        }
        return new FactSheet(facts, wide, scale, round);
    }

    /** A kind's facts as fitted: for a page this {@code wide}, in this {@link Ink#round}. */
    private record FactSheet(List<Fact> facts, float wide, float scale, int round) {
    }

    /** What it is about, its line, and its picture. */
    private record Fact(ItemStack icon, Component what, Component text) {
    }

    /** Where the last fact's words end with all of them written at {@code scale}. */
    private static float factsEnd(List<Fact> facts, float wide, float scale) {
        float y = FACTS_TOP;
        float end = y;
        for (Fact fact : facts) {
            float high = Ink.wrappedHeight(fact.text(), wide, scale, FACT_LINES);
            end = y + 5.0F + high;
            y += factHeight(high);
        }
        return end;
    }

    private static float factHeight(float words) {
        return Math.max(15.0F, words + 5.5F);
    }

    /** Where a fact's words begin: right of its picture. */
    private static float factText(PageCanvas canvas) {
        return canvas.left() + 18.0F;
    }

    /** A fact: what it is about in soft ink over its line, the picture at the left. Returns the next fact's top. */
    private static float fact(PageCanvas canvas, Fact fact, float y, float wide, float scale) {
        float x = canvas.left() + 3.0F;
        canvas.item(fact.icon(), x, y + 2.0F, 12.0F);
        float textX = factText(canvas);
        canvas.text(fact.what().copy().withStyle(style -> style.withColor(Ink.SOFT & 0xFFFFFF)), textX, y, 0.45F);
        float high = Ink.wrapped(canvas, fact.text(), textX, y + 5.0F, wide, scale, FACT_LINES);
        Slip.tip(canvas, x, y, canvas.width() - x, Math.max(16.0F, high + 6.0F),
                List.of(fact.what().copy().withStyle(ChatFormatting.YELLOW), fact.text()));
        return y + factHeight(high);
    }

    /** A fish in the top left corner: back to the grid page the kind is on. */
    private static void backToGrid(PageCanvas canvas, int gridSpread) {
        float size = 8.0F;
        canvas.item(new ItemStack(Items.COD), 3.0F, 3.0F, size);
        Slip.tip(canvas, 3.0F, 3.0F, size, size, List.of(Component.translatable(JOURNAL + "fish.back")));
        canvas.link(3.0F, 3.0F, size, size, gridKey(gridSpread));
    }

    private static void freshness(PageCanvas canvas, Item kind) {
        Minecraft minecraft = Minecraft.getInstance();
        long time = minecraft.level == null ? 0L : minecraft.level.getGameTime();
        double freshness = AnglerProgress.client().freshness(kind, time);
        String state = freshness >= FRESH ? "fresh" : freshness >= BORED ? "tired" : "bored";
        int colour = freshness >= FRESH ? Ink.WATER : freshness >= BORED ? Ink.GOLD : STALE;
        canvas.centred(Component.translatable(JOURNAL + "freshness." + state).withStyle(style -> style.withColor(colour & 0xFFFFFF)),
                71.0F, 0.45F);
        Slip.tip(canvas, 0.0F, 70.0F, canvas.width() - 5.0F, 5.0F,
                List.of(Component.translatable(JOURNAL + "freshness.how").withStyle(ChatFormatting.GRAY)));
    }

    static String pounds(double weight) {
        return Catches.pounds(weight);
    }

    private static ItemStack rodIcon(int strength) {
        return switch (strength) {
            case 2 -> new ItemStack(FishingItems.ROD.get());
            case 3 -> new ItemStack(Items.IRON_INGOT);
            case 4 -> new ItemStack(Items.DIAMOND);
            default -> {
                Item neptunium = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("aquaculture", "neptunium_ingot"));
                yield new ItemStack(neptunium == null || neptunium == Items.AIR ? Items.DIAMOND : neptunium);
            }
        };
    }

    private static ItemStack tipIcon(String tip) {
        return switch (tip) {
            case "small" -> new ItemStack(FishingItems.QUILL_FLOAT.get());
            case "big" -> new ItemStack(FishingItems.BRAIDED_LINE.get());
            case "void" -> GuideSpreads.item("tide", "void_hook", GuideSpreads.item("starcatcher", "cloud_bobber", Items.ENDER_PEARL).getItem());
            default -> GuideSpreads.item("aquaculture", "worm", Items.SPIDER_EYE);
        };
    }
}
