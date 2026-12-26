package com.pockyl.handson_fishing.gametest;

import com.teammetallurgy.aquaculture.api.AquacultureAPI;
import com.teammetallurgy.aquaculture.init.AquaItems;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.Fillets;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Fillets by size: a bigger fish gives more, a giant is cut a stack at a time down to its bones, a fish without weight as before.
 * Aquaculture's fillets: registered only with it ({@link AquacultureTests}).
 */
@PrefixGameTestTemplate(false)
public final class FilletTests {
    private FilletTests() {
    }

    /** A weighed fish gives its kind's fillets times its size to the 1.5: a heavy Atlantic cod about three times a light one. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 20)
    public static void filletsBySize(GameTestHelper helper) {
        Item cod = Anglers.item("aquaculture", "atlantic_cod");
        int light = cut(helper, weighed(cod, Catches.minWeight(cod), false));
        int heavy = cut(helper, weighed(cod, Catches.maxWeight(cod), false));
        check(helper, light == Fillets.whole(cod, Catches.minWeight(cod), false) && heavy == Fillets.whole(cod, Catches.maxWeight(cod), false),
                "the grid gives what the fish says: " + light + ", " + heavy);
        check(helper, light >= 1 && heavy >= light * 3 - 1, "a heavy fish gives about three times a light one: " + light + " -> " + heavy);
        int again = cut(helper, weighed(cod, Catches.maxWeight(cod), false));
        check(helper, again == heavy, "the same fish always gives the same: " + heavy + ", " + again);
        helper.succeed();
    }

    /** A fish without weight gives Aquaculture's own amount. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 20)
    public static void weightlessFishUnchanged(GameTestHelper helper) {
        int fillets = cut(helper, new ItemStack(Items.COD));
        check(helper, fillets == AquacultureAPI.FISH_DATA.getFilletAmount(Items.COD), "a plain cod gives Aquaculture's " + fillets);
        helper.succeed();
    }

    /** A giant is cut a stack at a time, its rest back in the grid named "Cut" and lighter each time, down to its bones. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 20)
    public static void giantCutInParts(GameTestHelper helper) {
        Item cod = Anglers.item("aquaculture", "atlantic_cod");
        ItemStack giant = weighed(cod, Catches.weightAt(cod, 8.0D), true);
        int all = Fillets.whole(cod, Catches.weight(giant), false);
        int bones = Fillets.bones(giant);
        check(helper, all > Fillets.PER_CUT * 2 && bones >= 3, "a cod eight times its size gives " + all + " fillets and " + bones + " bones");
        CraftingContainer grid = grid(giant, new ItemStack(AquaItems.WOODEN_FILLET_KNIFE.get()));
        int got = 0;
        int cuts = 0;
        double weight = Catches.weight(giant);
        // 1.21.1: the last cut leaves the bones in the fish's own slot (the recipe sees no empty one).
        while (!grid.getItem(0).isEmpty() && !grid.getItem(0).is(AquaItems.FISH_BONES.get()) && cuts < 10) {
            CraftingRecipe recipe = recipe(helper, grid);
            int fillets = recipe.assemble(grid.asCraftInput(), helper.getLevel().registryAccess()).getCount();
            check(helper, fillets == Math.min(Fillets.PER_CUT, all - got), "cut " + cuts + " gives " + fillets);
            got += fillets;
            cuts++;
            take(grid, recipe.getRemainingItems(grid.asCraftInput()));
            ItemStack rest = grid.getItem(0);
            if (!rest.isEmpty() && !rest.is(AquaItems.FISH_BONES.get())) {
                check(helper, Fillets.isCut(rest) && rest.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) && Catches.weight(rest) < weight && Catches.giant(rest),
                        "the rest is a cut giant, lighter: " + Catches.weight(rest));
                weight = Catches.weight(rest);
            }
        }
        check(helper, got == all && cuts == (all + Fillets.PER_CUT - 1) / Fillets.PER_CUT, "all " + all + " fillets in " + cuts + " cuts: " + got);
        boolean boned = false;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            boned |= grid.getItem(slot).is(AquaItems.FISH_BONES.get()) && grid.getItem(slot).getCount() == bones;
        }
        check(helper, boned, "its bones are left in the grid");
        check(helper, grid.getItem(1).getDamageValue() == cuts, "the knife wears one a cut: " + grid.getItem(1).getDamageValue());
        helper.succeed();
    }

    private static ItemStack weighed(Item kind, double weight, boolean giant) {
        ItemStack fish = new ItemStack(kind);
        double max = Catches.maxWeight(kind);
        Catches.write(fish, weight, weight / max, giant);
        return fish;
    }

    /** The fillets one cut of {@code fish} with a wooden knife gives. */
    private static int cut(GameTestHelper helper, ItemStack fish) {
        CraftingContainer grid = grid(fish, new ItemStack(AquaItems.WOODEN_FILLET_KNIFE.get()));
        return recipe(helper, grid).assemble(grid.asCraftInput(), helper.getLevel().registryAccess()).getCount();
    }

    /** All the fillets of {@code fish}, cut until nothing of it is left in the grid. */
    static int cutUp(GameTestHelper helper, ItemStack fish) {
        CraftingContainer grid = grid(fish.copy(), new ItemStack(AquaItems.WOODEN_FILLET_KNIFE.get()));
        int got = 0;
        // 1.21.1: the last cut leaves the bones in the fish's own slot.
        while (!grid.getItem(0).isEmpty() && !grid.getItem(0).is(AquaItems.FISH_BONES.get())) {
            CraftingRecipe recipe = recipe(helper, grid);
            got += recipe.assemble(grid.asCraftInput(), helper.getLevel().registryAccess()).getCount();
            take(grid, recipe.getRemainingItems(grid.asCraftInput()));
        }
        return got;
    }

    private static CraftingContainer grid(ItemStack fish, ItemStack knife) {
        CraftingContainer grid = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        }, 2, 2);
        grid.setItem(0, fish);
        grid.setItem(1, knife);
        return grid;
    }

    private static CraftingRecipe recipe(GameTestHelper helper, CraftingContainer grid) {
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), helper.getLevel()).orElseThrow().value();
    }

    /** What taking the result does to the grid: one of each item used, the remaining items put in their slots. */
    private static void take(CraftingContainer grid, NonNullList<ItemStack> remaining) {
        // 1.21.1: the remainders are the recipe's grid, cut to its items: here the grid's first row.
        for (int slot = 0; slot < remaining.size(); slot++) {
            if (!grid.getItem(slot).isEmpty()) {
                grid.removeItem(slot, 1);
            }
            if (!remaining.get(slot).isEmpty() && grid.getItem(slot).isEmpty()) {
                grid.setItem(slot, remaining.get(slot));
            }
        }
    }
}
