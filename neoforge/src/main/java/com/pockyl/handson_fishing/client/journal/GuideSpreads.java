package com.pockyl.handson_fishing.client.journal;

import com.pockyl.handson_fishing.rod.RodTackle;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.book.PageCanvas;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.FirstSteps;
import com.pockyl.handson_fishing.client.vr.HandWords;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;

import java.util.List;
import java.util.function.Predicate;

/**
 * The guide: how to fish, a chapter a spread. The left page is one drawing, moving where the thing moves; the right page is a few
 * numbered steps, each a small picture of what to press or hold and two short lines.
 */
final class GuideSpreads {
    private static final String JOURNAL = "journal." + HandsOnFishing.MOD_ID + ".";
    /** The cells of the two crafting grids drawn. */
    private static final float LARGE_CELL = 8.0F;
    private static final float SMALL_CELL = 6.0F;
    /** Text of a step, and of the drawings' few words. */
    private static final float STEP_TEXT = 0.5F;

    /** The chapters in the order a new angler needs them; {@code drawn} false: not written yet, left out of the contents. */
    enum Chapter {
        FIRST_ROD("first_rod", Sketch.STICKS, true, progress -> progress.did(FirstSteps.BLANK) || progress.did(FirstSteps.CAST)),
        BUILD("build", Sketch.RIGGED, true, progress -> progress.did(FirstSteps.CAST)),
        BAIT("bait", Sketch.BAIT, false, progress -> false),
        CAST("cast", Sketch.FLOAT, false, progress -> progress.did(FirstSteps.CAST)),
        STRIKE("strike", Sketch.FISH, false, progress -> progress.catches() > 0),
        FIGHT("fight", Sketch.BENT, false, progress -> progress.catches() > 0),
        // Fillets are Aquaculture's: without it the first fish landed is the step.
        LANDING("landing", Sketch.GIANT, false,
                progress -> progress.did(FirstSteps.FILLET) || !Aquaculture.loaded() && progress.catches() > 0),
        TACKLE("tackle", Sketch.REEL, false, progress -> false),
        SPOONS("spoons", Sketch.BRAID, false, progress -> false),
        WATER("water", Sketch.WATER_ANY, false, progress -> false);

        final String key;
        final Sketch icon;
        final boolean drawn;
        final Predicate<AnglerProgress> done;

        Chapter(String key, Sketch icon, boolean drawn, Predicate<AnglerProgress> done) {
            this.key = key;
            this.icon = icon;
            this.drawn = drawn;
            this.done = done;
        }

        String pageKey() {
            return "guide:" + key;
        }

        Component title() {
            return Component.translatable(JOURNAL + "chapter." + key);
        }
    }

    private GuideSpreads() {
    }

    // ---- The head of every chapter ----

    /** The chapter's number and name over its drawing, and the way back to the contents in the corner. */
    static void head(PageCanvas canvas, Chapter chapter) {
        AnglerJournal.contentsLink(canvas);
        Component title = Component.literal((chapter.ordinal() + 1) + ". ").append(chapter.title());
        Ink.heading(canvas, title, 14.0F, canvas.width() - 7.0F, 4.0F, 0.75F);
    }

    /** A numbered step on the right page: its picture is drawn by the caller in the room left of the text; returns its foot. */
    static float step(PageCanvas canvas, int number, float y, float pictureWide, Component text) {
        float x = canvas.left() + 2.0F;
        Ink.number(canvas, number, x, y);
        float textX = x + 11.0F + pictureWide;
        float high = Ink.wrapped(canvas, text, textX, y + 1.0F, canvas.width() - textX - 3.0F, STEP_TEXT, 3);
        return y + Math.max(13.0F, high + 5.0F);
    }

    // ---- 1. Your first rod: all of it wood and string ----

    static void firstRodLeft(PageCanvas canvas) {
        head(canvas, Chapter.FIRST_ROD);
        // The blank two ways: three sticks upright, or the shape every player tries first.
        float y = 18.0F;
        grid(canvas, recipe(HandsOnFishing.id("rod")), 5.0F, y, LARGE_CELL);
        Component or = Component.translatable(JOURNAL + "or");
        Ink.centred(canvas, or, 34.5F, y + 10.5F, 6.5F, STEP_TEXT, 1);
        grid(canvas, recipe(Identifier.fromNamespaceAndPath("minecraft", "fishing_rod")), 38.0F, y, LARGE_CELL);
        // Both make the blank: arrows meet on it.
        float blankX = 25.5F;
        float blankY = 57.0F;
        Sketch.ARROW_DOWN_RIGHT.draw(canvas, 15.0F, y + 26.5F);
        Sketch.ARROW_DOWN_LEFT.draw(canvas, 41.0F, y + 26.5F);
        ItemStack blank = new ItemStack(FishingItems.ROD.get());
        Sketch.BLANK.draw(canvas, blankX, blankY - 2.0F);
        Slip.tip(canvas, blankX, blankY - 2.0F, 16.0F, 16.0F, blank);
        canvas.centred(blank.getHoverName(), blankY + 16.0F, STEP_TEXT);
    }

    static void firstRodRight(PageCanvas canvas) {
        Ink.rightHeading(canvas, Component.translatable(JOURNAL + "first_rod.parts"), 5.0F, 0.6F);
        float y = 14.0F;
        y = part(canvas, recipe(HandsOnFishing.id("wooden_reel")), Sketch.REEL, y);
        // String is the plain line: no recipe, only the string itself.
        y = part(canvas, new ItemStack(Items.STRING), Sketch.STRING, y);
        part(canvas, recipe(HandsOnFishing.id("cork_float")), Sketch.FLOAT, y);
    }

    /** One part's recipe: its small grid, an arrow, the part and its name under it. */
    private static float part(PageCanvas canvas, Recipe<?> recipe, Sketch picture, float y) {
        float x = canvas.left() + 3.0F;
        grid(canvas, recipe, x, y, SMALL_CELL);
        Sketch.ARROW_ON.draw(canvas, x + 22.5F, y + 2.7F);
        return part(canvas, result(recipe), picture, y);
    }

    /**
     * One part as it is found, no recipe: the part where a recipe's result goes, its name under it with the room from the grid to the
     * page's edge (beside the part a long word had none).
     */
    private static float part(PageCanvas canvas, ItemStack made, Sketch picture, float y) {
        float x = canvas.left() + 3.0F;
        picture.icon(canvas, x + 36.0F, y - 1.0F, 11.0F);
        Slip.tip(canvas, x + 36.5F, y, 10.0F, 10.0F, made);
        Ink.centred(canvas, made.getHoverName(), x + 41.5F, y + 10.5F, 41.0F, 0.45F, 2);
        return y + 22.0F;
    }

    // ---- 2. Build it: Shift + right click, parts flying onto the rod ----

    /** The loop of the drawing, seconds: a part flies, lands, the next one; then the whole rod rests a while. */
    private static final float BUILD_LOOP = 6.5F;
    private static final float BUILD_START = 0.6F;
    private static final float BUILD_FLIGHT = 1.0F;
    private static final float BUILD_GAP = 1.3F;
    /** How long a part that landed takes to be drawn onto the rod. */
    private static final float BUILD_DRAWN = 0.3F;
    private static final float ROD_X = 3.0F;
    private static final float ROD_Y = 22.0F;
    private static final Sketch[] PARTS = {Sketch.REEL, Sketch.STRING, Sketch.FLOAT};
    /** Where each part goes on the drawing: the reel over the butt, the line at the tip, the float under it. */
    private static final float[][] PLACES = {{25.9F, 60.6F}, {55.0F, 29.3F}, {56.3F, 52.0F}};
    /** The square a part waits in, and the size it lands at. */
    private static final float WAITS = 11.0F;
    private static final float PART_LANDS = 13.0F;

    static void buildLeft(PageCanvas canvas) {
        head(canvas, Chapter.BUILD);
        // Sneak (the key as bound) + right click, over the rod; in a tracked hand (VR) the inventory button.
        float y = 13.0F;
        float x = 13.0F;
        float right = canvas.width() - 7.0F;
        boolean pressed = canvas.time() % BUILD_LOOP < BUILD_START + 0.3F;
        if (WorldHands.isTracking()) {
            x += Ink.key(canvas, Component.translatable(JOURNAL + "build.button"), x, y, right - x - 12.0F) + 3.0F;
            Ink.button(canvas, x, y - 0.5F, pressed);
        } else {
            x += Ink.key(canvas, HandsOnFishing.sneakKey(), x, y, right - x - 20.0F) + 3.0F;
            Sketch.PLUS.draw(canvas, x, y + 1.5F);
            x += 8.0F;
            Ink.mouse(canvas, x, y - 1.5F, true, pressed);
        }
        // The rod, gaining a part each time one lands on it: each comes onto the drawing as if it were drawn in.
        float t = canvas.time() % BUILD_LOOP;
        float[] shown = new float[PARTS.length];
        int landed = 0;
        for (int i = 0; i < PARTS.length; i++) {
            shown[i] = Ink.ease((t - BUILD_START - i * BUILD_GAP - BUILD_FLIGHT) / BUILD_DRAWN);
            if (shown[i] > 0.0F) {
                landed = i + 1;
            }
        }
        if (shown[0] < 1.0F) {
            Sketch.ROD.draw(canvas, ROD_X, ROD_Y);
        }
        Sketch.ROD_REEL.fade(canvas, ROD_X, ROD_Y, shown[0], 1);
        Sketch.ROD_LINE.fade(canvas, ROD_X, ROD_Y, shown[1], 2);
        Sketch.ROD_FLOAT.fade(canvas, ROD_X, ROD_Y, shown[2], 2);
        // The parts wait in a row at the foot, as in the scene, and fly in one by one along a dotted path drawn as they go.
        float rowY = 78.0F;
        for (int i = 0; i < PARTS.length; i++) {
            float fromX = 27.0F + i * 13.0F;
            float into = (t - BUILD_START - i * BUILD_GAP) / BUILD_FLIGHT;
            float toX = PLACES[i][0];
            float toY = PLACES[i][1];
            float bendX = (fromX + toX) / 2.0F + 8.0F;
            float bendY = Math.min(rowY, toY) + 6.0F;
            Ink.place(canvas, fromX, rowY, WAITS, false);
            float startX = fromX + WAITS / 2.0F;
            if (into < 0.0F) {
                PARTS[i].icon(canvas, fromX + 0.5F, rowY + 0.5F, WAITS - 1.0F);
            } else if (into < 1.0F) {
                float eased = Ink.ease(into);
                Ink.path(canvas, startX, rowY - 2.0F, bendX, bendY, toX, toY, eased, true);
                float size = Mth.lerp(eased, WAITS - 1.0F, PART_LANDS);
                PARTS[i].icon(canvas, Ink.bezier(startX, bendX, toX, eased) - size / 2.0F,
                        Ink.bezier(rowY - 2.0F, bendY, toY, eased) - size / 2.0F, size);
            }
        }
        Slip.tip(canvas, ROD_X, ROD_Y, Sketch.ROD.wide, Sketch.ROD.high, stage(landed));
    }

    static void buildRight(PageCanvas canvas) {
        // Below the ribbon: the first step's text would run under it.
        float y = 16.0F;
        float x = canvas.left() + 13.0F;
        // 1: sneak + right click with the blank in hand.
        Sketch.BLANK.icon(canvas, x, y - 1.0F, 12.0F);
        y = step(canvas, 1, y, 12.0F, HandWords.of(Component.translatable(JOURNAL + "build.open", HandsOnFishing.sneakKey())));
        // 2: a part dragged onto its faint place, or let go there by a tracked hand.
        Sketch.REEL.icon(canvas, x - 0.5F, y + 3.0F, 9.0F);
        Sketch.ARROW_HOP.draw(canvas, x + 4.0F, y - 2.5F);
        y = step(canvas, 2, y, 12.0F, HandWords.of(Component.translatable(JOURNAL + "build.place")));
        // 3: the rod turned by dragging, sized by the wheel; in the hand it turns by itself, and the button ends the building.
        if (WorldHands.isTracking()) {
            Ink.button(canvas, x, y, true);
        } else {
            Ink.mouse(canvas, x + 1.0F, y, false, true);
        }
        y = step(canvas, 3, y, 12.0F, HandWords.of(Component.translatable(JOURNAL + "build.turn")));
        // 4: reel, line and float on: ready.
        Sketch.RIGGED.icon(canvas, x - 0.5F, y - 1.0F, 12.0F);
        step(canvas, 4, y, 12.0F, Component.translatable(JOURNAL + "build.ready"));
    }

    // ---- Pieces ----

    /** The rod with the first {@code parts} of reel, line and float on it. */
    private static ItemStack stage(int parts) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        if (parts >= 1) {
            RodData.setReel(rod, new ItemStack(FishingItems.WOODEN_REEL.get()));
        }
        if (parts >= 2) {
            RodTackle.slots(rod).setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
        }
        if (parts >= 3) {
            RodTackle.slots(rod).setStackInSlot(RodTackle.BOBBER, new ItemStack(FishingItems.CORK_FLOAT.get()));
        }
        return rod;
    }

    /** Recipes read for the guide, by id, for one level (1.21.11 line: a client holds no recipes of its own). */
    private static final java.util.Map<Identifier, java.util.Optional<Recipe<?>>> READ = new java.util.HashMap<>();
    private static Object readFor;

    /**
     * The recipe of this id: the integrated server's in single player; on a server, as this mod's own data has it (the file in its
     * jar, read with the level's registries), which is what a server with the mod uses.
     */
    private static Recipe<?> recipe(Identifier id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return null;
        }
        if (readFor != minecraft.level) {
            READ.clear();
            readFor = minecraft.level;
        }
        return READ.computeIfAbsent(id, key -> java.util.Optional.ofNullable(read(minecraft, key))).orElse(null);
    }

    private static Recipe<?> read(Minecraft minecraft, Identifier id) {
        var server = minecraft.getSingleplayerServer();
        if (server != null) {
            return server.getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, id))
                    .map(holder -> (Recipe<?>) holder.value()).orElse(null);
        }
        String path = "/data/" + id.getNamespace() + "/recipe/" + id.getPath() + ".json";
        try (java.io.InputStream in = GuideSpreads.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            com.google.gson.JsonElement json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,
                    java.nio.charset.StandardCharsets.UTF_8));
            return Recipe.CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,
                    minecraft.level.registryAccess()), json).result().map(net.minecraft.core.Holder::value).orElse(null);
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    private static ItemStack result(Recipe<?> recipe) {
        Minecraft minecraft = Minecraft.getInstance();
        if (recipe == null || minecraft.level == null || recipe.display().isEmpty()) {
            return ItemStack.EMPTY;
        }
        return recipe.display().get(0).result().resolveForFirstStack(
                net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(minecraft.level));
    }

    /** A crafting grid of 3 x 3 cells {@code cell} wide, the recipe's things in it, going through their choices once a second. */
    private static void grid(PageCanvas canvas, Recipe<?> recipe, float x, float y, float cell) {
        float pitch = cell + 1.0F;
        (cell > SMALL_CELL ? Sketch.GRID_LARGE : Sketch.GRID_SMALL).draw(canvas, x - 0.5F, y - 0.5F);
        if (recipe == null) {
            return;
        }
        List<java.util.Optional<Ingredient>> ingredients = recipe instanceof ShapedRecipe shaped ? shaped.getIngredients()
                : recipe.placementInfo().ingredients().stream().map(java.util.Optional::of).toList();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        for (int i = 0; i < ingredients.size() && i < 9; i++) {
            List<ItemStack> choices = ingredients.get(i).map(ingredient -> ingredient.items().map(ItemStack::new).toList()).orElse(List.of());
            if (choices.isEmpty()) {
                continue;
            }
            ItemStack shown = choices.get((int) (System.currentTimeMillis() / 1000L % choices.size()));
            float cx = x + i % width * pitch + 0.5F;
            float cy = y + i / width * pitch + 0.5F;
            canvas.item(shown, cx, cy, cell - 1.0F);
            Slip.tip(canvas, cx, cy, cell - 1.0F, cell - 1.0F, shown);
        }
    }
}
