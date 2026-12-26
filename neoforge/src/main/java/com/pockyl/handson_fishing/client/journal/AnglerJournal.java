package com.pockyl.handson_fishing.client.journal;

import com.pockyl.handson_fishing.rod.RodTackle;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.client.book.BookPage;
import com.pockyl.diegesis.api.client.book.BookPageDrawer;
import com.pockyl.diegesis.api.client.book.BookSource;
import com.pockyl.diegesis.api.client.book.BookStyle;
import com.pockyl.diegesis.api.client.book.PageCanvas;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.FirstSteps;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.LevelGates;
import com.pockyl.handson_fishing.client.journal.GuideSpreads.Chapter;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The angler's journal, a book of spreads turned as a book is: the contents (the angler on the left, the guide's chapters as
 * pictures on the right, a door to the fish), the guide a chapter a spread, the fish (an index of waters, a grid for each water,
 * a spread for each kind). Until
 * the first fish is landed it opens at the chapter the angler needs now; after that where it was shut. All of it from the
 * angler's own record ({@link AnglerProgress#client()}).
 */
public final class AnglerJournal implements BookSource {
    /**
     * The journal's own paper, and nothing at all for the library's covers: the book under the pages is the one from the hand
     * ({@link JournalBody}). No search: the fish are a grid.
     */
    public static final BookStyle STYLE = BookStyle.DEFAULT.withTextures(HandsOnFishing.id("textures/entity/journal_unseen.png"),
            HandsOnFishing.id("textures/entity/journal_paper.png")).withSearch(false);

    /** A wet cup's ring over the fold, from this place on the left page. */
    private static final float STAIN_X = 43.0F;
    private static final float STAIN_Y = 80.0F;
    /** The library's page arrows: where they are, and the corner of the page that lights one. */
    private static final float ARROW_X = 7.0F;
    private static final float ARROW_Y = 81.0F;
    private static final float ARROW_LIT = 23.0F;
    private static final float ARROW_LIT_Y = 78.0F;
    /** The paper's dog-ear. */
    private static final Identifier MARKS = HandsOnFishing.id("textures/entity/journal_marks.png");
    private static final String KEY = HandsOnFishing.MOD_ID;
    private static final String JOURNAL = "journal." + KEY + ".";
    private static final String CONTENTS = "contents";
    private static final ChatFormatting DONE = ChatFormatting.GOLD;
    /** A chapter's tile on the contents: two across, five down. */
    private static final float TILE_WIDE = 31.0F;
    private static final float TILE_HIGH = 13.0F;
    /** The shade of the fold on a left page, kept clear. */
    private static final float FOLD = 5.0F;

    /**
     * What the pages were built from: the record (by identity: a new sync is a new tag), the language, the biome underfoot, the
     * book's kinds (new when Starcatcher's data is read again).
     */
    private Object builtFrom;
    private String builtIn;
    private Object builtHere;
    private Object builtKinds;
    private List<BookPage> pages = List.of();
    private final Map<Object, BookPageDrawer> lefts = new HashMap<>();
    private final Map<Object, BookPageDrawer> rights = new HashMap<>();

    public AnglerJournal() {
        SmoothSheet.prepare();
    }

    @Override
    public List<BookPage> pages(StationView view) {
        AnglerProgress progress = AnglerProgress.client();
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        Object here = FishSpreads.here();
        Object book = FishGuide.version();
        if (progress.data() == builtFrom && language.equals(builtIn) && here.equals(builtHere) && book == builtKinds) {
            return pages;
        }
        builtFrom = progress.data();
        builtIn = language;
        builtHere = here;
        builtKinds = book;
        lefts.clear();
        rights.clear();
        Ink.forget();
        FishSpreads.forget();
        List<BookPage> built = new ArrayList<>();
        List<FishSpreads.Group> groups = FishSpreads.groups(progress);
        List<Item> kinds = groups.stream().flatMap(group -> group.kinds().stream()).toList();
        // The index of waters when there is more than one (vanilla's fish alone live in any water): the door to the fish leads there.
        boolean indexed = groups.size() > 1;
        String door = indexed ? FishSpreads.INDEX : FishSpreads.gridKey(0);
        // The level asks the whole record, once for every level below it: worked out here and not at every drawing.
        int level = progress.level();
        List<LevelGates.Need> needs = level >= AnglerProgress.MAX_LEVEL ? List.of() : LevelGates.missing(progress, level + 1);
        built.add(spread(built.size(), CONTENTS, (canvas, page) -> contentsLeft(canvas, progress, level, needs, kinds, door),
                (canvas, page) -> contentsRight(canvas, progress)));
        built.add(spread(built.size(), Chapter.FIRST_ROD.pageKey(), (canvas, page) -> GuideSpreads.firstRodLeft(canvas),
                (canvas, page) -> GuideSpreads.firstRodRight(canvas)));
        built.add(spread(built.size(), Chapter.BUILD.pageKey(), (canvas, page) -> GuideSpreads.buildLeft(canvas),
                (canvas, page) -> GuideSpreads.buildRight(canvas)));
        // The grid: each water from a page of its own, two pages a spread; where each water and each kind is, for the links.
        List<FishSpreads.Run> runs = FishSpreads.runs(groups);
        Map<FishGuide.Habitat, Integer> waterAt = new EnumMap<>(FishGuide.Habitat.class);
        Map<Item, Integer> kindAt = new HashMap<>();
        for (int i = 0; i < runs.size(); i++) {
            FishSpreads.Run run = runs.get(i);
            waterAt.putIfAbsent(run.group().place(), i / 2);
            List<Item> of = run.group().kinds();
            for (int k = run.first(); k < Math.min(of.size(), run.first() + FishSpreads.PER_PAGE); k++) {
                kindAt.put(of.get(k), i / 2);
            }
        }
        if (indexed) {
            int caught = progress.kindsOf(kinds);
            built.add(spread(built.size(), FishSpreads.INDEX,
                    (canvas, page) -> FishSpreads.index(canvas, groups, 0, waterAt, caught, kinds.size(), progress),
                    (canvas, page) -> FishSpreads.index(canvas, groups, FishSpreads.INDEX_ROWS, waterAt, caught, kinds.size(), progress)));
        }
        String back = indexed ? FishSpreads.INDEX : CONTENTS;
        for (int spread = 0; spread * 2 < runs.size(); spread++) {
            FishSpreads.Run left = runs.get(spread * 2);
            FishSpreads.Run right = spread * 2 + 1 < runs.size() ? runs.get(spread * 2 + 1) : null;
            built.add(spread(built.size(), FishSpreads.gridKey(spread), (canvas, page) -> FishSpreads.grid(canvas, left, progress, back),
                    (canvas, page) -> FishSpreads.grid(canvas, right, progress, back)));
        }
        for (Item kind : kinds) {
            AnglerProgress.Record record = progress.record(kind);
            int grid = kindAt.getOrDefault(kind, 0);
            built.add(spread(built.size(), FishSpreads.key(kind), (canvas, page) -> FishSpreads.fishLeft(canvas, kind, record, grid),
                    (canvas, page) -> FishSpreads.fishRight(canvas, kind)));
        }
        pages = List.copyOf(built);
        return pages;
    }

    /**
     * The spread {@code at} this place in the book: its pages with what years by the water left on them, each on its own side (the sheet
     * of paper is one, mirrored), and the arrows to the pages before and after, where the library's own are ({@link PlainPages}).
     */
    private BookPage spread(int at, String key, BookPageDrawer left, BookPageDrawer right) {
        lefts.put(key, (canvas, page) -> {
            Sketch.STAIN.cut(canvas, STAIN_X, STAIN_Y, 0.0F, canvas.width() - STAIN_X, 0);
            if (at > 0) {
                boolean lit = canvas.hovered(0.0F, ARROW_LIT_Y, ARROW_LIT, canvas.height() - ARROW_LIT_Y);
                (lit ? Sketch.BACK_LIT : Sketch.BACK).draw(canvas, ARROW_X, ARROW_Y);
            }
            left.draw(canvas, page);
        });
        rights.put(key, (canvas, page) -> {
            Sketch.STAIN.cut(canvas, STAIN_X - canvas.width(), STAIN_Y, canvas.width() - STAIN_X, Sketch.STAIN.wide, 0);
            canvas.image(MARKS, 64, 16, 48, 0.0F, 7, 7, 64.0F, 88.0F, 7, 7, 0xFFFFFFFF, 0);
            if (at < pages.size() - 1) {
                boolean lit = canvas.hovered(canvas.width() - ARROW_LIT, ARROW_LIT_Y, ARROW_LIT, canvas.height() - ARROW_LIT_Y);
                (lit ? Sketch.ON_LIT : Sketch.ON).draw(canvas, canvas.width() - ARROW_X - Sketch.ON.wide, ARROW_Y);
            }
            right.draw(canvas, page);
        });
        return new BookPage(key, new ItemStack(Items.PAPER), List.of());
    }

    @Override
    public boolean spreads() {
        return true;
    }

    @Override
    public BookPageDrawer leftDrawer(BookPage page) {
        return lefts.get(page.key());
    }

    @Override
    public BookPageDrawer drawer(BookPage page) {
        return rights.get(page.key());
    }

    @Override
    public boolean marksReady() {
        return false;
    }

    @Override
    public boolean sorted() {
        return false;
    }

    @Override
    public String memory() {
        return KEY + ":journal";
    }

    @Override
    public boolean openByDefault() {
        return true;
    }

    /**
     * Until the first fish is landed, the chapter the angler needs now: no blank yet, the first rod; a blank and no rod with a line,
     * building it. Then null: the book opens where it was shut.
     */
    @Override
    public Object current(StationView view) {
        AnglerProgress progress = AnglerProgress.client();
        if (progress.catches() > 0 || progress.did(FirstSteps.CAST)) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return null;
        }
        Inventory inventory = minecraft.player.getInventory();
        boolean blank = false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(FishingItems.ROD.get())) {
                blank = true;
                if (RodData.hasLine(stack)) {
                    return null;
                }
            }
        }
        return (blank ? Chapter.BUILD : Chapter.FIRST_ROD).pageKey();
    }

    // ---- The contents ----

    /** The journal in the top left corner of a spread: back to the contents. */
    static void contentsLink(PageCanvas canvas) {
        float size = 8.0F;
        Sketch.JOURNAL.icon(canvas, 2.5F, 2.5F, size + 1.0F);
        Slip.tip(canvas, 3.0F, 3.0F, size, size, List.of(Component.translatable(JOURNAL + "contents")));
        canvas.link(3.0F, 3.0F, size, size, CONTENTS);
    }

    /** The angler: level and rank, the bar to the next level and what it wants, the tally; then the door to the fish. */
    private static void contentsLeft(PageCanvas canvas, AnglerProgress progress, int level, List<LevelGates.Need> needs, List<Item> kinds,
            String door) {
        float x = 5.0F;
        float wide = canvas.width() - FOLD - x - 3.0F;
        Sketch.LEVEL.icon(canvas, x, 4.0F, 15.0F);
        Ink.heading(canvas, Component.translatable(JOURNAL + "level.title", level), x + 17.0F, x + wide, 5.0F, 0.75F);
        Ink.heading(canvas, Component.translatable("rank." + KEY + "." + level).withStyle(ChatFormatting.DARK_AQUA), x + 17.0F, x + wide,
                13.0F, 0.55F);
        rank(canvas, progress, level, needs, x, 22.0F, wide);
        Ink.rule(canvas, x, 44.0F, wide);
        float y = 47.0F;
        if (progress.catches() == 0) {
            Ink.wrapped(canvas, Component.translatable(JOURNAL + "no_fish"), x, y + 1.0F, wide, 0.5F, 3);
        } else {
            tally(canvas, Sketch.FISH, Component.translatable(JOURNAL + "stat.caught", progress.catches()), x, y, wide);
            tally(canvas, Sketch.WEIGHT, Component.translatable(JOURNAL + "stat.heaviest",
                    FishSpreads.pounds(progress.heaviest())), x, y + 8.0F, wide);
            if (progress.giants() > 0) {
                tally(canvas, Sketch.GIANT, Component.translatable(JOURNAL + "stat.giants", progress.giants()),
                        x, y + 16.0F, wide);
            }
        }
        fishDoor(canvas, progress, kinds, door, x, 69.0F, wide);
    }

    /** The bar to the next level, and under it the one line that matters now: what the level still wants, else the experience. */
    private static void rank(PageCanvas canvas, AnglerProgress progress, int level, List<LevelGates.Need> needs, float x, float y, float wide) {
        boolean top = level >= AnglerProgress.MAX_LEVEL;
        boolean waits = !needs.isEmpty() && progress.xp() >= AnglerProgress.xpFor(level + 1);
        float share;
        Component under;
        if (waits) {
            share = 1.0F;
            under = LevelGates.text(needs.get(0)).copy().withStyle(style -> style.withColor(Ink.GOLD & 0xFFFFFF));
        } else if (top && progress.xp() >= AnglerProgress.GIANT_XP_FULL) {
            share = 1.0F;
            under = Component.translatable(JOURNAL + "max").withStyle(DONE);
        } else {
            int from = AnglerProgress.xpFor(level);
            int to = top ? AnglerProgress.GIANT_XP_FULL : AnglerProgress.xpFor(level + 1);
            share = to > from ? (float) (progress.xp() - from) / (to - from) : 0.0F;
            under = Component.translatable(JOURNAL + "xp", progress.xp(), to);
        }
        Ink.bar(canvas, x, y - 0.5F, share, top);
        List<Component> about = new ArrayList<>(List.of(Component.translatable(JOURNAL + "xp.name"),
                Component.translatable(JOURNAL + "xp.how").withStyle(ChatFormatting.GRAY)));
        if (!needs.isEmpty()) {
            about.add(Component.translatable(JOURNAL + "needs", level + 1).withStyle(ChatFormatting.YELLOW));
            needs.forEach(need -> about.add(LevelGates.text(need).copy().withStyle(ChatFormatting.GRAY)));
        }
        Slip.tip(canvas, x, y - 2.0F, wide, 7.0F, about);
        // One line, a little smaller if that keeps its number on it; two for the waters still to fish.
        float high = Ink.wrapped(canvas, under, x, y + 5.0F, wide, 0.45F, canvas.measure(under, 0.4F) <= wide ? 1 : 2);
        // What bites now, in one line: the most the level keeps away.
        Ink.wrapped(canvas, Component.translatable(JOURNAL + bites(level)), x, y + 5.0F + Math.max(6.0F, high), wide, 0.45F, 2);
    }

    private static String bites(int level) {
        if (level < AnglerProgress.BIG_KINDS_LEVEL) {
            return "comes.no_big_kinds";
        }
        if (level < AnglerProgress.BIGGEST_KINDS_LEVEL) {
            return "comes.no_biggest_kinds";
        }
        double size = AnglerProgress.sizeShare(level);
        return "comes." + (size < 0.5D ? "small" : size < 0.8D ? "medium" : size < 1.0D ? "large" : "any");
    }

    private static void tally(PageCanvas canvas, Sketch icon, Component text, float x, float y, float wide) {
        icon.icon(canvas, x - 0.5F, y - 0.5F, 8.0F);
        Ink.wrapped(canvas, text, x + 9.0F, y + 1.5F, wide - 9.0F, 0.5F, 1);
    }

    /** The door to the fish: three of them (caught ones in colour), the count, all of it a link to the grid. */
    private static void fishDoor(PageCanvas canvas, AnglerProgress progress, List<Item> kinds, String door, float x, float y, float wide) {
        float high = 12.0F;
        boolean under = canvas.hovered(x, y, wide, high);
        Ink.row(canvas, Sketch.ROW_DOOR, x, y, wide, under);
        for (int i = 0; i < 3 && i < kinds.size(); i++) {
            ItemStack fish = new ItemStack(kinds.get(i));
            if (progress.record(kinds.get(i)) != null) {
                canvas.item(fish, x + 1.5F + i * 9.0F, y + 2.0F, 8.0F);
            } else {
                PencilShape.draw(canvas, fish, x + 1.5F + i * 9.0F, y + 2.0F, 8.0F);
            }
        }
        Ink.heading(canvas, Component.translatable(JOURNAL + "fish.title", progress.kindsOf(kinds), kinds.size()), x + 30.0F,
                x + wide - 1.0F, y + 3.5F, 0.55F);
        canvas.link(x, y, wide, high, door);
    }

    /**
     * How to fish: the written chapters as pictures, two across, a tick on what the angler has done. A chapter not written yet is
     * left out (players read a faint tile as locked and looked for a way to open it).
     */
    private static void contentsRight(PageCanvas canvas, AnglerProgress progress) {
        Ink.rightHeading(canvas, Component.translatable(JOURNAL + "guide"), 4.0F, 0.75F);
        float x0 = canvas.left() + 2.0F;
        List<Chapter> chapters = Arrays.stream(Chapter.values()).filter(chapter -> chapter.drawn).toList();
        for (int i = 0; i < chapters.size(); i++) {
            Chapter chapter = chapters.get(i);
            float x = x0 + i % 2 * (TILE_WIDE + 1.0F);
            float y = 14.0F + i / 2 * TILE_HIGH;
            if (canvas.hovered(x, y, TILE_WIDE, TILE_HIGH - 1.0F)) {
                Ink.row(canvas, Sketch.ROW_DOOR, x, y, TILE_WIDE, false);
            }
            chapter.icon.icon(canvas, x + 0.5F, y + 0.5F, 11.0F);
            Ink.wrapped(canvas, chapter.title(), x + 12.5F, y + 2.0F, TILE_WIDE - 13.0F, 0.45F, 2);
            if (chapter.done.test(progress)) {
                Sketch.TICK.draw(canvas, x + 7.0F, y + 7.0F, Sketch.TICK.wide, 3);
            }
            canvas.link(x, y, TILE_WIDE, TILE_HIGH - 1.0F, chapter.pageKey());
        }
    }

    /** Stars as glyphs: the ones earned gold, up to four grey; a giant's fifth. */
    public static MutableComponent stars(int stars) {
        int shown = Math.max(4, stars);
        MutableComponent line = Component.empty();
        line.append(Component.literal("★".repeat(Math.max(0, stars))).withStyle(ChatFormatting.GOLD));
        line.append(Component.literal("★".repeat(Math.max(0, shown - stars))).withStyle(ChatFormatting.DARK_GRAY));
        return line;
    }
}
