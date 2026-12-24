package com.pockyl.handson_fishing.client.journal;

import com.pockyl.handson_fishing.rod.RodTackle;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.core.registries.BuiltInRegistries;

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
import java.util.function.Supplier;

/**
 * The guide: how to fish, a chapter a spread. The left page is one drawing, moving where the thing moves; the right page is a few
 * numbered steps, each a small picture of what to press or hold and two short lines.
 */
final class GuideSpreads {
    private static final String JOURNAL = "journal." + HandsOnFishing.MOD_ID + ".";
    /** Text of a step, and of the drawings' few words. */
    private static final float STEP_TEXT = 0.5F;

    /** The chapters in the order a new angler needs them; {@code drawn} false: not written yet, left out of the contents. */
    enum Chapter {
        FIRST_ROD("first_rod", () -> new ItemStack(Items.CRAFTING_TABLE), true, progress -> progress.did(FirstSteps.CAST)),
        BUILD("build", GuideSpreads::rigged, true, progress -> progress.did(FirstSteps.CAST)),
        BAIT("bait", () -> item("aquaculture", "worm", Items.SPIDER_EYE), false, progress -> false),
        CAST("cast", () -> new ItemStack(FishingItems.CORK_FLOAT.get()), false, progress -> progress.did(FirstSteps.CAST)),
        STRIKE("strike", () -> new ItemStack(Items.COD), false, progress -> progress.catches() > 0),
        FIGHT("fight", () -> new ItemStack(FishingItems.BRAIDED_LINE.get()), false, progress -> progress.catches() > 0),
        // Fillets are Aquaculture's: without it the first fish landed is the step.
        LANDING("landing", () -> item("aquaculture", "fish_fillet_raw", Items.COD), false,
                progress -> progress.did(FirstSteps.FILLET) || !Aquaculture.loaded() && progress.catches() > 0),
        TACKLE("tackle", () -> new ItemStack(FishingItems.WOODEN_REEL.get()), false, progress -> false),
        SPOONS("spoons", () -> item("handson_fishing", "copper_spoon"), false, progress -> false),
        WATER("water", () -> new ItemStack(Items.BREAD), false, progress -> false);

        final String key;
        final Supplier<ItemStack> icon;
        final boolean drawn;
        final Predicate<AnglerProgress> done;

        Chapter(String key, Supplier<ItemStack> icon, boolean drawn, Predicate<AnglerProgress> done) {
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
        grid(canvas, recipe(HandsOnFishing.id("rod")), 5.0F, y, 8.0F);
        Component or = Component.translatable(JOURNAL + "or");
        Ink.centred(canvas, or, 34.5F, y + 10.5F, 6.5F, STEP_TEXT, 1);
        grid(canvas, recipe(Identifier.fromNamespaceAndPath("minecraft", "fishing_rod")), 38.0F, y, 8.0F);
        // Both make the blank: arrows meet on it.
        float blankX = 25.5F;
        float blankY = 57.0F;
        Ink.arrow(canvas, 17.0F, y + 26.0F, 17.0F, blankY + 4.0F, blankX - 2.0F, blankY + 6.0F, Ink.SOFT);
        Ink.arrow(canvas, 50.0F, y + 26.0F, 50.0F, blankY + 4.0F, blankX + 18.0F, blankY + 6.0F, Ink.SOFT);
        ItemStack blank = new ItemStack(FishingItems.ROD.get());
        canvas.item(blank, blankX, blankY - 2.0F, 16.0F);
        Slip.tip(canvas, blankX, blankY - 2.0F, 16.0F, 16.0F, blank);
        canvas.centred(blank.getHoverName(), blankY + 16.0F, STEP_TEXT);
    }

    static void firstRodRight(PageCanvas canvas) {
        Ink.rightHeading(canvas, Component.translatable(JOURNAL + "first_rod.parts"), 5.0F, 0.6F);
        float y = 14.0F;
        y = part(canvas, recipe(HandsOnFishing.id("wooden_reel")), y);
        // String is the plain line: no recipe, only the string itself.
        y = part(canvas, new ItemStack(Items.STRING), y);
        part(canvas, recipe(HandsOnFishing.id("cork_float")), y);
    }

    /** One part's recipe: its small grid, an arrow, the part and its name under it. */
    private static float part(PageCanvas canvas, Recipe<?> recipe, float y) {
        float x = canvas.left() + 3.0F;
        grid(canvas, recipe, x, y, 6.0F);
        Ink.arrow(canvas, x + 23.0F, y + 5.0F, x + 28.0F, y + 5.0F, x + 33.0F, y + 5.0F, Ink.SOFT);
        return part(canvas, result(recipe), y);
    }

    /**
     * One part as it is found, no recipe: the part where a recipe's result goes, its name under it with the room from the grid to the
     * page's edge (beside the part a long word had none).
     */
    private static float part(PageCanvas canvas, ItemStack made, float y) {
        float x = canvas.left() + 3.0F;
        canvas.item(made, x + 36.5F, y, 10.0F);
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
            Ink.plus(canvas, x, y + 1.5F);
            x += 8.0F;
            Ink.mouse(canvas, x, y - 1.5F, true, pressed);
        }
        // The rod, gaining a part each time one lands on it.
        float t = canvas.time() % BUILD_LOOP;
        ItemStack[] parts = {new ItemStack(FishingItems.WOODEN_REEL.get()), new ItemStack(Items.STRING),
                new ItemStack(FishingItems.CORK_FLOAT.get())};
        int landed = 0;
        for (int i = 0; i < parts.length; i++) {
            if (t >= BUILD_START + i * BUILD_GAP + BUILD_FLIGHT) {
                landed = i + 1;
            }
        }
        float rodX = 6.0F;
        float rodY = 26.0F;
        float rodSize = 44.0F;
        ItemStack rod = stage(landed);
        canvas.item(rod, rodX, rodY, rodSize);
        // Where each part goes on the rod's picture: the reel low on the butt, the line along it, the float at the tip.
        float[][] places = {{20.0F, 56.0F}, {30.0F, 46.0F}, {46.0F, 32.0F}};
        // The parts wait in a row at the foot, as in the scene, and fly in one by one along a dotted path drawn as they go.
        float rowY = 76.0F;
        for (int i = 0; i < parts.length; i++) {
            float fromX = 28.0F + i * 12.0F;
            float from = BUILD_START + i * BUILD_GAP;
            float into = (t - from) / BUILD_FLIGHT;
            float toX = places[i][0];
            float toY = places[i][1];
            float bendX = (fromX + toX) / 2.0F + 10.0F;
            float bendY = Math.min(rowY, toY) - 4.0F;
            if (into < 0.0F) {
                canvas.rect(fromX - 1.0F, rowY - 1.0F, 10.0F, 10.0F, Ink.WELL, 0);
                canvas.item(parts[i], fromX, rowY, 8.0F);
                Ink.path(canvas, fromX + 4.0F, rowY - 2.0F, bendX, bendY, toX, toY, 1.0F, Ink.FAINT);
            } else if (into < 1.0F) {
                float eased = Ink.ease(into);
                canvas.rect(fromX - 1.0F, rowY - 1.0F, 10.0F, 10.0F, Ink.WELL, 0);
                Ink.path(canvas, fromX + 4.0F, rowY - 2.0F, bendX, bendY, toX, toY, eased, Ink.WATER);
                float px = Ink.bezier(fromX + 4.0F, bendX, toX, eased);
                float py = Ink.bezier(rowY - 2.0F, bendY, toY, eased);
                float size = Mth.lerp(eased, 8.0F, 10.0F);
                canvas.item(parts[i], px - size / 2.0F, py - size / 2.0F, size);
            } else {
                canvas.rect(fromX - 1.0F, rowY - 1.0F, 10.0F, 10.0F, Ink.WELL, 0);
            }
        }
        Slip.tip(canvas, rodX, rodY, rodSize, rodSize, rod);
    }

    static void buildRight(PageCanvas canvas) {
        // Below the ribbon: the first step's text would run under it.
        float y = 16.0F;
        float x = canvas.left() + 13.0F;
        // 1: sneak + right click with the blank in hand.
        canvas.item(new ItemStack(FishingItems.ROD.get()), x, y, 10.0F);
        y = step(canvas, 1, y, 12.0F, HandWords.of(Component.translatable(JOURNAL + "build.open", HandsOnFishing.sneakKey())));
        // 2: a part dragged onto its faint place, or let go there by a tracked hand.
        canvas.item(new ItemStack(FishingItems.WOODEN_REEL.get()), x, y + 3.0F, 8.0F);
        Ink.arrow(canvas, x + 4.0F, y + 2.0F, x + 7.0F, y - 2.0F, x + 9.0F, y + 2.0F, Ink.WATER);
        y = step(canvas, 2, y, 12.0F, HandWords.of(Component.translatable(JOURNAL + "build.place")));
        // 3: the rod turned by dragging, sized by the wheel; in the hand it turns by itself, and the button ends the building.
        if (WorldHands.isTracking()) {
            Ink.button(canvas, x, y, true);
        } else {
            Ink.mouse(canvas, x + 1.0F, y, false, true);
        }
        y = step(canvas, 3, y, 12.0F, HandWords.of(Component.translatable(JOURNAL + "build.turn")));
        // 4: reel, line and float on: ready.
        canvas.item(rigged(), x, y, 10.0F);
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

    /** A rod ready to cast: reel, line and float. */
    static ItemStack rigged() {
        return stage(3);
    }

    static ItemStack item(String namespace, String path) {
        return item(namespace, path, Items.STRING);
    }

    /** An item of another mod, {@code fallback} when that mod is not installed. */
    static ItemStack item(String namespace, String path, Item fallback) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(namespace, path));
        return new ItemStack(item == null || item == Items.AIR ? fallback : item);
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
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                canvas.rect(x + column * pitch, y + row * pitch, cell, cell, Ink.WELL, 0);
            }
        }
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
