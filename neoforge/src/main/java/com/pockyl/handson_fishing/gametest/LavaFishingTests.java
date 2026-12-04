package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.LavaFishing;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RetiredRods;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.tackle.CatchRoll;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests that need Lava Fishing (and so Aquaculture): its hooks on our rod fish lava, what comes from lava is its catch, its
 * rods are retired. Registered only when it is installed ({@link #register}); {@code runGameTestServerLava} runs these.
 */
@PrefixGameTestTemplate(false)
public final class LavaFishingTests {
    private LavaFishingTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (LavaFishing.loaded()) {
            event.register(LavaFishingTests.class);
        }
    }

    /** Its hooks go on our hook slot and fish lava, each with its stats in our balance; Aquaculture's nether star hook does not. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void lavaFishingHooksFishLava(GameTestHelper helper) {
        for (String name : List.of("obsidian", "double_obsidian", "glowstone", "quartz", "soul_sand", "obsidian_note")) {
            ItemStack hook = aquaHook(name);
            check(helper, Tackle.fits(RodTackle.HOOK, hook) && name.equals(Tackle.hook(hook).name()), "its " + name + " hook is a hook");
            check(helper, TackleTable.of(hook).features().contains(TackleTable.LAVA), "its " + name + " hook fishes lava");
        }
        ItemStack hydrothermal = new ItemStack(Anglers.item(LavaFishing.MOD_ID, "hydrothermal_hook"));
        check(helper, Tackle.fits(RodTackle.HOOK, hydrothermal) && TackleTable.of(hydrothermal).features().contains(TackleTable.LAVA),
                "the hydrothermal hook fishes lava");
        check(helper, TackleTable.of(aquaHook("double_obsidian")).features().contains(TackleTable.DOUBLE)
                && Tackle.hook(aquaHook("double_obsidian")).doubleCatch() > 0.0D, "the double obsidian hook catches two");
        check(helper, TackleTable.of(aquaHook("glowstone")).get(Stat.LUCK) == 1, "the glowstone hook keeps its luck");
        check(helper, TackleTable.of(aquaHook("obsidian_note")).features().contains(TackleTable.NOTE), "the obsidian note hook rings");
        check(helper, !TackleTable.of(aquaHook("nether_star")).features().contains(TackleTable.LAVA),
                "Aquaculture's nether star hook fishes water only");
        check(helper, !TackleTable.of(aquaHook("iron")).features().contains(TackleTable.LAVA), "an iron hook does not fish lava");
        helper.succeed();
    }

    /** With its obsidian hook our float comes down on lava and lies at its surface, as on water. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 120)
    public static void floatRidesLava(GameTestHelper helper) {
        LavaTests.floatRidesLava(helper, aquaHook("obsidian"));
    }

    /**
     * Rolled on lava with its obsidian hook, what comes is Lava Fishing's: its lava fish about eight rolls in ten (weighed by our
     * data, not its 100 to 200 lb), its junk and treasure the rest; never a fish of the water.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void lavaGivesLavaFishingsCatch(GameTestHelper helper) {
        Anglers.Out angler = LavaTests.onLava(helper, aquaHook("obsidian"));
        int rolls = 1000;
        int fish = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        for (int i = 0; i < rolls; i++) {
            for (ItemStack stack : CatchRoll.roll(angler.tackle())) {
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                kinds.merge(id, 1, Integer::sum);
                if (stack.is(ItemTags.FISHES)) {
                    fish++;
                    check(helper, id.startsWith(LavaFishing.MOD_ID + ":"), "a fish of the water came from lava: " + id);
                }
            }
        }
        angler.leave(helper);
        HandsOnFishing.LOGGER.info("Rolled on lava with Lava Fishing: {}", kinds);
        double share = fish / (double) rolls;
        check(helper, share > 0.75D && share < 0.92D, "its table decides fish or junk: fish share " + share + " " + kinds);
        FishTraits.Weights lobster = FishTraits.of(Anglers.item(LavaFishing.MOD_ID, "flame_squat_lobster"));
        check(helper, lobster != null && lobster.max() < 5.0D, "its fish weigh by our data: " + lobster);
        helper.succeed();
    }

    /** Its two rods are retired: no recipe makes them, one in loot is our blank of its material. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void lavaFishingRodsRetired(GameTestHelper helper) {
        RecipeManager recipes = helper.getLevel().getRecipeManager();
        Set<Item> retired = new HashSet<>();
        LavaFishing.rods().keySet().forEach(id -> retired.add(BuiltInRegistries.ITEM.get(id)));
        check(helper, retired.size() == 2 && !retired.contains(Items.AIR), "its two rods exist: " + retired);
        for (RecipeHolder<?> recipe : recipes.getRecipes()) {
            Item made = recipe.value().getResultItem(helper.getLevel().registryAccess()).getItem();
            check(helper, !retired.contains(made), "a recipe still makes " + made + ": " + recipe.id());
        }
        ItemStack obsidian = RetiredRods.replacement(new ItemStack(Anglers.item(LavaFishing.MOD_ID, "obsidian_fishing_rod")));
        check(helper, obsidian != null && obsidian.is(FishingItems.ROD.get()) && RodData.material(obsidian) == RodMaterial.IRON,
                "its obsidian rod is our iron blank: " + obsidian);
        check(helper, RetiredRods.material(Anglers.item(LavaFishing.MOD_ID, "netherite_fishing_rod")) == RodMaterial.DIAMOND,
                "its netherite rod is our diamond blank");
        check(helper, recipes.byKey(ResourceLocation.fromNamespaceAndPath("aquaculture", "obsidian_hook")).isPresent()
                || recipes.getRecipes().stream().anyMatch(recipe -> recipe.value().getResultItem(helper.getLevel().registryAccess())
                .is(Anglers.item("aquaculture", "obsidian_hook"))), "its obsidian hook is still made");
        helper.succeed();
    }

    private static ItemStack aquaHook(String name) {
        return new ItemStack(Anglers.item("aquaculture", name + "_hook"));
    }
}
