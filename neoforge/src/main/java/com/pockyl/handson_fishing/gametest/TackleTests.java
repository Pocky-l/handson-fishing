package com.pockyl.handson_fishing.gametest;

import com.teammetallurgy.aquaculture.item.AquaFishingRodItem;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.registries.DeferredHolder;

import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.LineStyle;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.LineItem;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.station.RodSlots;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The tackle roster: every reel, line and float goes on the rod, is crafted from what it says, and nothing else is. */
final class TackleTests {
    /** Our crafting recipes, by id: each must be the only recipe its ingredients make. */
    private static final List<String> RECIPES = List.of("rod", "wooden_reel", "copper_reel", "iron_reel", "golden_reel", "prismarine_reel",
            "neptunium_reel", "silk_line", "braided_line", "glow_line", "quill_float", "cork_float", "glow_float", "duck_float",
            "toadstool_float", "puffer_float", "carrot_on_a_stick", "warped_fungus_on_a_stick", "angler_journal");

    private TackleTests() {
    }

    /**
     * Every reel sits on the reel seat; every line goes in Aquaculture's line slot, any float in its bobber slot once a line is
     * on; the look reads the reel's, line's and float's kinds; lines and floats dye as leather does.
     */
    static void tackleOnTheRod(GameTestHelper helper) {
        for (DeferredHolder<Item, Item> reel : FishingItems.REEL_ITEMS) {
            ItemStack rod = new ItemStack(FishingItems.ROD.get());
            SlotStorage seat = RodSlots.reel(rod);
            check(helper, seat.mayPlace(0, new ItemStack(reel.get())), "the seat takes " + reel.getId());
            seat.set(0, new ItemStack(reel.get()));
            RodParts parts = RodParts.of(rod);
            String kind = reel.getId().getPath().replace("_reel", "");
            check(helper, parts != null && kind.equals(parts.reel()), "the look shows the " + kind + " reel: " + parts);
        }
        for (DeferredHolder<Item, LineItem> line : FishingItems.LINES) {
            ItemStack rod = new ItemStack(FishingItems.ROD.get());
            SlotStorage tackle = RodSlots.tackle(rod);
            ItemStack stack = new ItemStack(line.get());
            check(helper, tackle.mayPlace(RodSlots.LINE, stack) && !tackle.mayPlace(RodSlots.BOBBER, stack), "the line slot takes " + line.getId());
            tackle.set(RodSlots.LINE, stack);
            RodParts parts = RodParts.of(rod);
            check(helper, parts != null && parts.line() && parts.lineStyle() == line.get().style()
                    && parts.lineColor() == line.get().defaultColor(), "the look shows the " + line.getId() + " in its own colour: " + parts);
        }
        ItemStack aquaLine = new ItemStack(com.teammetallurgy.aquaculture.init.AquaItems.FISHING_LINE.get());
        check(helper, com.pockyl.handson_fishing.rod.Dyes.color(aquaLine) == com.pockyl.handson_fishing.rod.AquaLineColor.UNDYED,
                "Aquaculture's undyed line is light");
        ItemStack lime = com.pockyl.handson_fishing.rod.Dyes.dye(new ItemStack(FishingItems.BRAIDED_LINE.get()),
                List.of(DyeItem.byColor(DyeColor.LIME)));
        check(helper, LineItem.styleOf(lime) == LineStyle.BRAIDED && com.pockyl.handson_fishing.rod.Dyes.color(lime)
                == DyeRamps.dyeColor(DyeColor.LIME), "a braided line dyes lime and stays braided");
        for (DeferredHolder<Item, FloatItem> item : FishingItems.FLOATS) {
            ItemStack rod = new ItemStack(FishingItems.ROD.get());
            SlotStorage tackle = RodSlots.tackle(rod);
            ItemStack stack = new ItemStack(item.get());
            check(helper, !tackle.mayPlace(RodSlots.BOBBER, stack), item.getId() + " waits for a line");
            tackle.set(RodSlots.LINE, new ItemStack(FishingItems.SILK_LINE.get()));
            check(helper, tackle.mayPlace(RodSlots.BOBBER, stack) && !tackle.mayPlace(RodSlots.LINE, stack), "the bobber slot takes " + item.getId());
            tackle.set(RodSlots.BOBBER, stack);
            RodParts parts = RodParts.of(rod);
            check(helper, parts != null && parts.bobber() && item.get().kind().equals(parts.floatKind())
                    && parts.bobberColor() == item.get().defaultColor(), "the look shows the " + item.getId() + ": " + parts);
            check(helper, AquaFishingRodItem.getBobber(rod).is(item.get()), "the float is in Aquaculture's own slot");
        }
        ItemStack bobber = new ItemStack(BuiltInRegistries.ITEM.getValue(id("aquaculture", "bobber")));
        check(helper, FloatItem.DEFAULT_KIND.equals(FloatItem.kindOf(bobber)), "Aquaculture's bobber is the classic float");
        check(helper, !RodSlots.reel(new ItemStack(FishingItems.ROD.get())).mayPlace(0, new ItemStack(FishingItems.QUILL_FLOAT.get())),
                "a float is no reel");
        helper.succeed();
    }

    /**
     * Each of our recipes is there, makes what it says from ingredients that exist, is unlocked by a recipe advancement, and is
     * the only recipe its grid makes (no clash with vanilla, Aquaculture or each other).
     */
    static void tackleRecipes(GameTestHelper helper) {
        RecipeManager recipes = Anglers.recipes(helper);
        for (String name : RECIPES) {
            Identifier key = id("handson_fishing", name);
            Optional<? extends Recipe<?>> found = Anglers.recipe(helper, key);
            check(helper, found.isPresent() && found.get() instanceof CraftingRecipe, "a crafting recipe " + key);
            CraftingRecipe recipe = (CraftingRecipe) found.get();
            for (Ingredient ingredient : Anglers.ingredients(recipe)) {
                check(helper, !Anglers.options(ingredient).isEmpty(), key + " has an ingredient nothing is");
            }
            net.minecraft.world.item.crafting.CraftingInput grid = grid(recipe).asCraftInput();
            List<net.minecraft.world.item.crafting.RecipeHolder<CraftingRecipe>> matching = recipes.recipeMap()
                    .getRecipesFor(RecipeType.CRAFTING, grid, helper.getLevel()).toList();
            List<Identifier> ids = new ArrayList<>();
            matching.forEach(match -> ids.add(match.id().identifier()));
            check(helper, ids.equals(List.of(key)), key + " is the only recipe of its grid: " + ids);
            if (!name.endsWith("_on_a_stick")) {
                check(helper, recipe.assemble(grid, helper.getLevel().registryAccess()).is(
                        BuiltInRegistries.ITEM.getValue(key)), key + " makes its item");
            }
            String folder = name.endsWith("_on_a_stick") ? "transportation" : "equipment";
            net.minecraft.advancements.AdvancementHolder unlock = helper.getLevel().getServer().getAdvancements().get(id("handson_fishing",
                    "recipes/" + folder + "/" + name));
            check(helper, unlock != null && unlock.value().rewards().recipes().stream().anyMatch(unlocked -> unlocked.identifier().equals(key)),
                    "an advancement unlocks " + key);
        }
        net.minecraft.advancements.AdvancementHolder aquaculture = helper.getLevel().getServer().getAdvancements().get(id("handson_fishing",
                "recipes/equipment/aquaculture_tackle"));
        check(helper, aquaculture != null && aquaculture.value().rewards().recipes().stream()
                        .anyMatch(recipe -> recipe.identifier().equals(id("aquaculture", "fishing_line"))),
                "the blank unlocks Aquaculture's line, bobber and hook");
        helper.succeed();
    }

    /** A grid holding one of each of the recipe's ingredients, where a shaped recipe puts them. */
    private static TransientCraftingContainer grid(CraftingRecipe recipe) {
        TransientCraftingContainer grid = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        }, 3, 3);
        List<Optional<Ingredient>> ingredients = recipe instanceof ShapedRecipe shaped ? shaped.getIngredients()
                : Anglers.ingredients(recipe).stream().map(Optional::of).toList();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        for (int i = 0; i < ingredients.size(); i++) {
            List<ItemStack> items = ingredients.get(i).map(Anglers::options).orElse(List.of());
            int slot = recipe instanceof ShapedRecipe ? i / width * 3 + i % width : i;
            grid.setItem(slot, items.isEmpty() ? ItemStack.EMPTY : items.get(0).copy());
        }
        return grid;
    }

    @SuppressWarnings("removal")
    private static Identifier id(String namespace, String path) {
        return Identifier.fromNamespaceAndPath(namespace, path);
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
