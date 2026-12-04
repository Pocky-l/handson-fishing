package com.pockyl.handson_fishing.client.journal;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.core.registries.BuiltInRegistries;

import com.pockyl.diegesis.api.client.book.PageCanvas;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.registry.FishingItems;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The fish: a grid of every kind, those living where the angler stands first (marked), then by the level they bite from; a kind
 * not caught yet is its black shape. A tile opens the kind's spread: the fish big with the best catch on the left, where and how
 * on the right.
 */
final class FishSpreads {
    private static final String JOURNAL = "journal." + HandsOnFishing.MOD_ID + ".";
    /** Tiles a page: three across, four down. */
    static final int PER_PAGE = 12;
    private static final int COLUMNS = 3;
    private static final float TILE = 16.0F;
    private static final float PITCH = 17.0F;
    private static final float TILES_TOP = 13.0F;
    private static final int SHAPE = 0xFF000000;
    /** A kind at least this fresh bites eagerly; under {@link #BORED} it is bored of the bait. */
    private static final double FRESH = 0.8D;
    private static final double BORED = 0.4D;
    private static final int STALE = 0xFFA0402A;
    private static final float FACT_SCALE = 0.5F;

    private FishSpreads() {
    }

    /** Every kind, in the grid's order: here first, then by the level it bites from, then by name. */
    static List<Item> ordered() {
        List<Item> kinds = new ArrayList<>(FishGuide.kinds());
        kinds.sort(Comparator.<Item>comparingInt(kind -> livesHere(kind) ? 0 : 1).thenComparingInt(FishGuide::levelFor)
                .thenComparing(kind -> new ItemStack(kind).getHoverName().getString()));
        return kinds;
    }

    /** What the grid is ordered by besides the record: the biome under the angler. */
    static Object here() {
        Holder<Biome> biome = biome();
        return biome == null ? "" : biome.unwrapKey().map(Object::toString).orElse("");
    }

    /** Whether {@code kind} is caught in the biome the angler stands in, by the tags Aquaculture's loot table checks. */
    static boolean livesHere(Item kind) {
        Holder<Biome> biome = biome();
        if (biome == null) {
            return false;
        }
        boolean sea = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH);
        return switch (FishGuide.habitat(kind)) {
            case ANY -> true;
            case COLD_SEA -> sea && biome.is(Tags.Biomes.IS_COLD);
            case COOL_SEA -> sea && !biome.is(Tags.Biomes.IS_HOT);
            case SEA -> sea;
            case DRY -> biome.is(Tags.Biomes.IS_DRY) && !biome.is(Tags.Biomes.IS_COLD);
            case JUNGLE -> biome.is(BiomeTags.IS_JUNGLE);
            case SWAMP -> biome.is(Tags.Biomes.IS_SWAMP);
            case MUSHROOM -> biome.is(Tags.Biomes.IS_MUSHROOM);
            case FRESH -> !sea && !biome.is(Tags.Biomes.IS_DESERT) && !biome.is(BiomeTags.IS_JUNGLE);
        };
    }

    private static Holder<Biome> biome() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null || minecraft.player == null ? null : minecraft.level.getBiome(minecraft.player.blockPosition());
    }

    static String key(Item kind) {
        return "fish:" + BuiltInRegistries.ITEM.getKey(kind);
    }

    static String gridKey(int spread) {
        return "fish:grid:" + spread;
    }

    // ---- The grid ----

    /** One page of tiles from {@code first}; the left page of a grid spread has the count over it, the right one the legend. */
    static void grid(PageCanvas canvas, List<Item> kinds, int first, AnglerProgress progress) {
        if (canvas.leftPage()) {
            AnglerJournal.contentsLink(canvas);
            Ink.heading(canvas, Component.translatable(JOURNAL + "fish.title", progress.kindsOf(kinds), kinds.size()), 14.0F,
                    canvas.width() - 7.0F, 4.0F, 0.7F);
        } else {
            float x = canvas.left() + 3.0F;
            canvas.rect(x, 5.0F, 2.0F, 2.0F, Ink.WATER, 2);
            canvas.text(Component.translatable(JOURNAL + "here"), x + 4.0F, 4.3F, 0.45F);
        }
        float open = canvas.leftPage() ? canvas.width() - 5.0F : canvas.width() - canvas.left();
        float x0 = canvas.left() + (open - (COLUMNS * PITCH - 1.0F)) / 2.0F;
        for (int i = 0; i < PER_PAGE && first + i < kinds.size(); i++) {
            Item kind = kinds.get(first + i);
            float x = x0 + i % COLUMNS * PITCH;
            float y = TILES_TOP + i / COLUMNS * PITCH;
            tile(canvas, kind, progress.record(kind), x, y);
        }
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
        boolean here = livesHere(kind);
        if (here) {
            canvas.rect(x + TILE - 3.0F, y + 1.0F, 2.0F, 2.0F, Ink.WATER, 2);
        }
        List<Component> lines = new ArrayList<>();
        lines.add(fish.getHoverName());
        lines.add(Component.translatable(FishGuide.habitat(kind).key()).withStyle(ChatFormatting.GRAY));
        if (here) {
            lines.add(Component.translatable(JOURNAL + "here").withStyle(ChatFormatting.DARK_AQUA));
        }
        canvas.tooltip(x, y, TILE, TILE, lines);
        canvas.link(x, y, TILE, TILE, key(kind));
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
            canvas.tooltip(middle - size / 2.0F, 10.0F, size, size, fish);
        } else {
            canvas.silhouette(fish, middle - size / 2.0F, 10.0F, size, SHAPE);
        }
        canvas.centred(new ItemStack(kind).getHoverName().copy(), 48.0F, 0.8F);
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
        FishGuide.Habitat habitat = FishGuide.habitat(kind);
        int strength = FishGuide.strengthFor(kind);
        int from = FishGuide.levelFor(kind);
        int power = FishGuide.bigPower(kind);
        String tip = power <= 2 ? "small" : power >= 4 ? "big" : "middle";
        // Below the ribbon at the top right.
        float y = 15.0F;
        MutableComponent where = Component.translatable(habitat.key());
        if (livesHere(kind)) {
            where.append(Component.literal(" ")).append(Component.translatable(JOURNAL + "here.short").withStyle(style -> style.withColor(Ink.WATER & 0xFFFFFF)));
        }
        y = fact(canvas, new ItemStack(habitat.icon()), Component.translatable(JOURNAL + "where"), where, y);
        y = fact(canvas, rodIcon(strength), Component.translatable(JOURNAL + "rod"), Component.translatable(JOURNAL + "rod." + strength
                + (strength >= 5 && !Aquaculture.loaded() ? "_alone" : "")), y);
        y = fact(canvas, new ItemStack(Items.EXPERIENCE_BOTTLE), Component.translatable(JOURNAL + "angler"),
                from <= 1 ? Component.translatable(JOURNAL + "level.any") : Component.translatable(JOURNAL + "level.from", from), y);
        fact(canvas, tipIcon(tip), Component.translatable(JOURNAL + "tip"), Component.translatable(JOURNAL + "tip." + tip), y);
    }

    /** A fact: what it is about in soft ink over its line, the picture at the left. Returns the next fact's top. */
    private static float fact(PageCanvas canvas, ItemStack icon, Component what, Component text, float y) {
        float x = canvas.left() + 3.0F;
        canvas.item(icon, x, y + 2.0F, 12.0F);
        float textX = x + 15.0F;
        float wide = canvas.width() - textX - 3.0F;
        canvas.text(what.copy().withStyle(style -> style.withColor(Ink.SOFT & 0xFFFFFF)), textX, y, 0.45F);
        float high = canvas.wrapped(text, textX, y + 5.0F, wide, FACT_SCALE, 3);
        canvas.tooltip(x, y, canvas.width() - x, Math.max(16.0F, high + 6.0F), List.of(what.copy().withStyle(ChatFormatting.YELLOW), text));
        return y + Math.max(15.0F, high + 7.0F);
    }

    /** A fish in the top left corner: back to the grid page the kind is on. */
    private static void backToGrid(PageCanvas canvas, int gridSpread) {
        float size = 8.0F;
        canvas.item(new ItemStack(Items.COD), 3.0F, 3.0F, size);
        canvas.tooltip(3.0F, 3.0F, size, size, List.of(Component.translatable(JOURNAL + "fish.back")));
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
        canvas.tooltip(0.0F, 70.0F, canvas.width() - 5.0F, 5.0F,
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
            default -> GuideSpreads.item("aquaculture", "worm", Items.SPIDER_EYE);
        };
    }
}
