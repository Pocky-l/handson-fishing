package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.angler.LevelGates;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherRods;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherTackle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.RetiredRods;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests that need Starcatcher: its fish in vanilla's place at our hook, its sizes as our weights, its baits on our hook,
 * its stand-in fish swimming as the fish that comes, and a catch on our rod in its fishing guide. Registered only when it is
 * installed ({@link #register}); {@code runGameTestServerStarcatcher} runs these.
 */
@PrefixGameTestTemplate(false)
public final class StarcatcherTests {
    private static final ResourceLocation STAND_IN = ResourceLocation.fromNamespaceAndPath(Starcatcher.MOD_ID, "fish");
    private static final String MADE_UP = "a part made up by the tests";

    private StarcatcherTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (Starcatcher.loaded()) {
            event.register(StarcatcherTests.class);
            event.register(StarcatcherCatchTests.class);
        }
    }

    /**
     * Rolled at a float, vanilla's fish come as Starcatcher's fish of the spot, while vanilla's table still decides how often a fish
     * comes at all.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void starcatcherFishComeInVanillasPlace(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        int rolls = 2000;
        int fish = 0;
        int starcatcher = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        for (int i = 0; i < rolls; i++) {
            List<ItemStack> loot = CatchRoll.roll(angler.tackle());
            if (loot.isEmpty() || !loot.get(0).is(ItemTags.FISHES)) {
                continue;
            }
            fish++;
            String id = BuiltInRegistries.ITEM.getKey(loot.get(0).getItem()).toString();
            kinds.merge(id, 1, Integer::sum);
            if (id.startsWith(Starcatcher.MOD_ID + ":")) {
                starcatcher++;
            }
        }
        angler.leave(helper);
        HandsOnFishing.LOGGER.info("Fish rolled with Starcatcher in the test pool: {}", kinds);
        double share = fish / (double) rolls;
        check(helper, share > (Tide.loaded() ? 0.7D : 0.85D) && share < 0.95D, "vanilla's table still decides fish or junk: fish share " + share);
        check(helper, starcatcher > fish / (Tide.loaded() ? 10 : 4), "Starcatcher's fish come in vanilla's place: " + kinds);
        helper.succeed();
    }

    /** Starcatcher's fish weigh as it sizes them: its average weight less and more one deviation. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void starcatcherFishWeighByTheirSize(GameTestHelper helper) {
        Item pike = Anglers.item(Starcatcher.MOD_ID, "aquamarine_pike");
        FishTraits.Weights weights = FishTraits.of(pike);
        check(helper, weights != null && FishTraits.known(pike), "Starcatcher's aquamarine pike has weights");
        // Its pike: 5000 g on average, 3000 g either way.
        check(helper, Math.abs(weights.min() - 2000.0D / 453.59237D) < 0.01D && Math.abs(weights.max() - 8000.0D / 453.59237D) < 0.01D,
                "2 kg to 8 kg: " + weights);
        check(helper, FishTraits.of(Items.COD) == FishTraits.all().get(Items.COD), "vanilla's cod keeps our data's weights");
        helper.succeed();
    }

    /** Starcatcher's baits go on our hook as baits: the pull of bread, their own stats on top. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void starcatcherBaitsArePlainBait(GameTestHelper helper) {
        for (String name : List.of("worm", "cherry_bait", "legendary_bait")) {
            ItemStack bait = new ItemStack(Anglers.item(Starcatcher.MOD_ID, name));
            check(helper, Tackle.isBait(bait) && Tackle.baitLure(bait) == Tackle.baitLure(new ItemStack(Items.BREAD)),
                    "Starcatcher's " + name + " is a plain bait");
        }
        // What two of its catches bite on alone: the lilac minnow (its King of the Frost) and a wither skeleton skull (its Wither).
        check(helper, Tackle.isBait(new ItemStack(Anglers.item(Starcatcher.MOD_ID, "lilac_minnow"))), "its lilac minnow is a bait");
        check(helper, Tackle.isBait(new ItemStack(Items.WITHER_SKELETON_SKULL)), "a wither skeleton skull is a bait with Starcatcher");
        helper.succeed();
    }

    /**
     * Starcatcher's fish open the level gates as kinds caught with their stars, and the journal lists them: four of its kinds at four
     * stars do what vanilla's four would.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 20)
    public static void starcatcherFishOpenTheGates(GameTestHelper helper) {
        Player player = Anglers.onBank(helper, false);
        AnglerProgress progress = AnglerProgress.of(player);
        List<Item> theirs = FishGuide.kinds().stream()
                .filter(kind -> BuiltInRegistries.ITEM.getKey(kind).getNamespace().equals(Starcatcher.MOD_ID) && Starcatcher.weights(kind) != null)
                .limit(4).toList();
        check(helper, theirs.size() == 4, "Starcatcher has four kinds with sizes: " + theirs);
        for (Item kind : theirs) {
            progress.add(kind, 1.0D, 4, 1, 0.0D, true, 0L);
        }
        check(helper, progress.kindsOf(FishGuide.kinds()) == 4, "the journal lists them");
        // By vanilla's kinds: with Aquaculture the gates want more than four.
        List<Item> vanilla = List.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH);
        for (int level = 2; level <= AnglerProgress.MAX_LEVEL; level++) {
            List<LevelGates.Need> needs = LevelGates.missing(progress, level, vanilla).stream()
                    .filter(need -> !need.what().equals("giants") && !need.what().equals("long_giant")).toList();
            check(helper, needs.isEmpty(), "level " + level + " with Starcatcher's fish wants " + needs);
        }
        progress.reset();
        helper.succeed();
    }

    /** A fish of Starcatcher's swims as its stand-in, wearing that fish, and lands as it. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 20)
    public static void standInSwimsAsTheFish(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
        Item pike = Anglers.item(Starcatcher.MOD_ID, "aquamarine_pike");
        check(helper, LiveFish.typeOf(pike).map(type -> STAND_IN.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type))).orElse(false),
                "its pike swims as Starcatcher's stand-in");
        LiveFish fish = LiveFish.atHook(helper.getLevel(), helper.absoluteVec(new Vec3(5.5D, 1.5D, 5.5D)), pike);
        check(helper, fish != null && LiveFish.itemOf(fish.entity()).is(pike), "the stand-in wears the pike and lands as it");
        helper.runAfterDelay(2, () -> {
            check(helper, LiveFish.itemOf(fish.entity()).is(pike), "and keeps wearing it");
            fish.entity().discard();
            helper.succeed();
        });
    }

    /**
     * A fish of Starcatcher's in the water (its stand-in) comes to our hook, is played and landed on our rod; it lands with
     * Starcatcher's weight from ours, is written into the angler's guide and counted once as a fish caught.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 1600)
    public static void starcatcherCatchGoesInItsGuide(GameTestHelper helper) {
        Item minnow = Anglers.item(Starcatcher.MOD_ID, "crystalback_minnow");
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        AbstractFish wild = (AbstractFish) LiveFish.typeOf(minnow).orElseThrow().create(helper.getLevel());
        Starcatcher.dress(wild, minnow);
        Vec3 at = helper.absoluteVec(new Vec3(4.5D, 0.5D, 6.5D));
        wild.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(wild);
        boolean[] came = {false};
        helper.runAfterDelay(5, () -> {
            TackleEntity tackle = angler.tackle();
            tackle.onLine().somethingComes(List.of(new ItemStack(minnow)));
            LiveFish live = tackle.onLine().liveFish();
            came[0] = live != null && live.entity() == wild;
            tackle.onLine().hook(List.of(new ItemStack(minnow)), angler.rod());
        });
        helper.onEachTick(() -> {
            TackleEntity tackle = angler.tackle();
            if (!tackle.isRemoved() && tackle.state().fighting() && tackle.state() != TackleState.LIFT
                    && !tackle.onLine().fight().locked()) {
                angler.reel();
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(angler.tackle().isRemoved(), "still fishing: " + angler.tackle().state());
            check(helper, came[0], "Starcatcher's stand-in in the pool came to the hook");
            ItemStack landed = ItemStack.EMPTY;
            for (ItemStack stack : player.getInventory().items) {
                if (stack.is(minnow)) {
                    landed = stack;
                }
            }
            check(helper, !landed.isEmpty(), "the minnow is in the inventory");
            double weight = Catches.weight(landed);
            double grams = StarcatcherBridge.gramsOn(landed);
            check(helper, weight > 0.0D && Math.abs(grams - weight * 453.59237D) < 0.5D,
                    "Starcatcher's weight is ours: " + grams + " g for " + weight + " lb");
            check(helper, StarcatcherBridge.inGuide(player, minnow), "and Starcatcher's guide has it");
            int counted = player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT));
            check(helper, counted == 1, "counted once as a fish caught: " + counted);
            check(helper, player.getInventory().contains(new ItemStack(Anglers.item(Starcatcher.MOD_ID, "starcatcher_guide"))),
                    "its guide comes with the first fish, as with vanilla's rod");
            nothingFailed(helper);
            angler.leave(helper);
        });
    }

    /**
     * Its rods are retired: no recipe makes one (its own, the one from vanilla's rod, the skins), ours makes its guide of a book and a
     * fish, the tabs and recipe viewers leave them out, and loot gives our rod with its tackle on it instead.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void starcatcherRodsRetired(GameTestHelper helper) {
        RecipeManager recipes = helper.getLevel().getRecipeManager();
        for (RecipeHolder<?> recipe : recipes.getRecipes()) {
            ItemStack made = recipe.value().getResultItem(helper.getLevel().registryAccess());
            check(helper, !Starcatcher.isRod(made.getItem()), "a recipe still makes a Starcatcher rod: " + recipe.id());
        }
        check(helper, recipes.byKey(ResourceLocation.fromNamespaceAndPath(Starcatcher.MOD_ID, "starcatcher_rod")).isEmpty(), "its rod's recipe is gone");
        check(helper, recipes.byKey(HandsOnFishing.id("starcatcher_guide")).isPresent(), "its guide is made of a book and a fish");
        Item rodItem = Anglers.item(Starcatcher.MOD_ID, "starcatcher_rod");
        check(helper, Starcatcher.rods().size() >= 13 && RetiredRods.stacks().stream().anyMatch(stack -> stack.is(rodItem)),
                "its rods are hidden from tabs and recipe viewers: " + Starcatcher.rods().size());
        ItemStack old = StarcatcherBridge.rodWith(rodItem, sc("copper_hook"), sc("leaf_bobber"), sc("worm"));
        old.set(DataComponents.CUSTOM_NAME, Component.literal("Old Faithful"));
        ItemStack rod = RetiredRods.replacement(old);
        check(helper, rod != null && rod.getItem() instanceof RodItem, "loot gives our rod in its place");
        check(helper, RodTackle.hookStack(rod).is(sc("copper_hook").getItem()) && RodTackle.bobber(rod).is(sc("leaf_bobber").getItem())
                && RodTackle.bait(rod).is(sc("worm").getItem()), "its hook, bobber and bait are on ours");
        check(helper, RodTackle.line(rod).is(Items.STRING) && RodData.missing(rod) == null, "with string for a line it fishes at once");
        check(helper, rod.getHoverName().getString().equals("Old Faithful"), "its name is kept");
        helper.succeed();
    }

    /** One of its rods in an angler's inventory becomes ours, the baits our slot does not hold given back. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void starcatcherRodRebuiltInTheInventory(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        ItemStack worms = sc("worm");
        worms.setCount(3);
        player.getInventory().setItem(4, StarcatcherBridge.rodWith(Anglers.item(Starcatcher.MOD_ID, "iceborn_rod"), sc("split_hook"),
                sc("golden_bobber"), worms));
        check(helper, StarcatcherRods.rebuildIn(player), "the rod was found");
        ItemStack rod = player.getInventory().getItem(4);
        check(helper, rod.getItem() instanceof RodItem && RodTackle.bait(rod).getCount() == 1, "our rod in its slot, one worm on the hook");
        check(helper, player.getInventory().countItem(sc("worm").getItem()) == 2, "the other two worms given back");
        check(helper, !StarcatcherRods.rebuildIn(player), "nothing left to rebuild");
        helper.succeed();
    }

    /**
     * Its hooks, bobbers and baits go on our slots with our stats, drawn with our models: ours tinted where one fits, ones made for
     * them where none does (the models are in the jar).
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void starcatcherTackleOnOurSlots(GameTestHelper helper) {
        for (String hook : List.of("hook", "vanilla_hook", "wood_hook", "gold_hook", "heavy_hook", "split_hook", "copper_hook",
                "exposed_copper_hook", "weathered_copper_hook", "oxidised_copper_hook", "amethyst_hook", "shiny_hook", "mossy_hook",
                "stone_hook", "echoing_hook", "frozen_hook", "rusty_hook")) {
            check(helper, Tackle.fits(RodTackle.HOOK, sc(hook)), "its " + hook + " goes on our hook slot");
        }
        for (String bobber : List.of("bobber", "vanilla_bobber", "steady_bobber", "clear_bobber", "golden_bobber", "glowing_bobber",
                "dripstone_bobber", "leaf_bobber", "slimey_bobber", "cloud_bobber")) {
            check(helper, Tackle.fits(RodTackle.BOBBER, sc(bobber)), "its " + bobber + " goes on our float slot");
        }
        check(helper, Tackle.hook(sc("copper_hook")).name().equals("starcatcher_copper")
                && TackleTable.of(sc("copper_hook")).get(Stat.SENSITIVITY) == 2, "its copper hook: its own model, quick to set");
        check(helper, Tackle.hook(sc("wood_hook")).name().equals("bone"), "its wood hook is our first hook, the bone one");
        check(helper, Tackle.hook(sc("gold_hook")).name().equals("gold") && TackleTable.of(sc("gold_hook")).get(Stat.LUCK) == 1,
                "its gold hook is our gold hook");
        check(helper, Tackle.hook(sc("split_hook")).doubleCatch() > 0.0D
                && TackleTable.of(sc("split_hook")).features().contains(TackleTable.DOUBLE), "its split hook catches two now and then");
        check(helper, TackleTable.of(sc("echoing_hook")).features().contains(StarcatcherTackle.NEW_KINDS), "the echoing hook calls new kinds");
        check(helper, TackleTable.of(sc("amethyst_hook")).features().contains(TackleTable.LAVA), "the amethyst hook fishes lava");
        // Every bobber is drawn as its item looks: a model of its own, never one of our floats, none shared by two bobbers.
        Set<String> floatKinds = new HashSet<>();
        for (String bobber : List.of("bobber", "vanilla_bobber", "steady_bobber", "clear_bobber", "golden_bobber", "glowing_bobber",
                "dripstone_bobber", "leaf_bobber", "slimey_bobber", "cloud_bobber")) {
            String kind = FloatItem.kindOf(sc(bobber));
            check(helper, StarcatcherTackle.FLOAT_MODELS.contains(kind) && floatKinds.add(kind),
                    "its " + bobber + " drawn with its own model, not " + kind);
        }
        check(helper, FloatItem.kindOf(sc("clear_bobber")).equals("starcatcher_clear"), "its clear bobber drawn as the glass ball");
        check(helper, TackleTable.of(sc("cloud_bobber")).get(Stat.CAST) == 3 && TackleTable.of(sc("bobber")).isEmpty(), "bobber stats");
        check(helper, TackleTable.of(sc("legendary_bait")).get(Stat.BITE) == 2
                && TackleTable.of(sc("meteorological_bait")).features().contains(StarcatcherTackle.ANY_WEATHER), "bait stats");
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        var slots = RodTackle.slots(rod);
        slots.setStackInSlot(RodTackle.LINE, new ItemStack(Items.STRING));
        slots.setStackInSlot(RodTackle.HOOK, sc("mossy_hook"));
        slots.setStackInSlot(RodTackle.BOBBER, sc("golden_bobber"));
        RodParts parts = RodParts.of(rod);
        check(helper, parts != null && "starcatcher_mossy".equals(parts.hook()) && "starcatcher_golden".equals(parts.floatKind()),
                "drawn on our rod: its mossy hook, its golden bobber as the gold ball");
        for (String model : StarcatcherTackle.HOOK_MODELS) {
            check(helper, inJar("models/item/rod/hook/" + model + ".json"), "a model for the hook " + model);
        }
        for (String model : StarcatcherTackle.FLOAT_MODELS) {
            check(helper, inJar("models/item/rod/float/" + model + ".json"), "a model for the float " + model);
        }
        helper.succeed();
    }

    /**
     * Every hook, bobber and bait of its own this version of Starcatcher puts on its rods goes on ours (one it adds later is seen
     * here), but for its blue herring, a fish that Starcatcher 6 also takes as bait for its puzzle boxes.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void everyStarcatcherTackleIsKnown(GameTestHelper helper) {
        Map<String, Integer> slots = Map.of("hooks", RodTackle.HOOK, "bobbers", RodTackle.BOBBER, "baits", RodTackle.BAIT);
        slots.forEach((tag, slot) -> {
            TagKey<Item> takes = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Starcatcher.MOD_ID, tag));
            int own = 0;
            for (Item item : BuiltInRegistries.ITEM) {
                ItemStack stack = new ItemStack(item);
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
                if (stack.is(takes) && Starcatcher.MOD_ID.equals(id.getNamespace()) && !id.getPath().equals("blue_herring")) {
                    own++;
                    check(helper, Tackle.fits(slot, stack), id + " of its " + tag + " goes on our rod");
                }
            }
            check(helper, own >= 10, "its " + tag + " are read: " + own);
        });
        helper.succeed();
    }

    /**
     * A call this version of Starcatcher does not have turns off that part alone: its hooks, bobbers, baits and fish stay on our rod.
     * (With Starcatcher 6 the first fish landed took them all away, until the game was started again.)
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void oneFailedCallTakesNothingElse(GameTestHelper helper) {
        int[] calls = {0};
        for (int i = 0; i < 2; i++) {
            check(helper, !Starcatcher.attempt(MADE_UP, () -> {
                calls[0]++;
                throw new NoSuchMethodError("made up by the tests");
            }), "a call that is not there is not done");
        }
        check(helper, calls[0] == 1 && Starcatcher.failed().contains(MADE_UP), "it is known as failed and not made again: " + calls[0]);
        Starcatcher.forgetFailure(MADE_UP);
        for (int i = 0; i < 2; i++) {
            Starcatcher.attempt(MADE_UP, () -> {
                calls[0]++;
                throw new IllegalStateException("made up by the tests");
            });
        }
        check(helper, calls[0] == 3, "one that failed on what it was given is made again: " + calls[0]);
        check(helper, Starcatcher.loaded() && Tackle.fits(RodTackle.HOOK, sc("copper_hook")) && Tackle.fits(RodTackle.BAIT, sc("worm")),
                "its hooks and baits still go on our rod");
        check(helper, FloatItem.kindOf(sc("clear_bobber")).equals("starcatcher_clear") && !TackleTable.of(sc("clear_bobber")).isEmpty(),
                "its bobbers are still drawn as themselves, with their stats");
        check(helper, FishTraits.of(Anglers.item(Starcatcher.MOD_ID, "aquamarine_pike")) != null, "its fish still have their sizes");
        Starcatcher.forgetFailure(MADE_UP);
        helper.succeed();
    }

    /** Checks that no part of the compatibility failed so far, in this test or in one that ran before it. */
    static void nothingFailed(GameTestHelper helper) {
        Set<String> failed = new HashSet<>(Starcatcher.failed());
        failed.remove(MADE_UP);
        check(helper, failed.isEmpty(), "this version of Starcatcher does not do all we ask of it: " + failed);
    }

    private static ItemStack sc(String name) {
        return new ItemStack(Anglers.item(Starcatcher.MOD_ID, name));
    }

    private static boolean inJar(String path) {
        return StarcatcherTests.class.getClassLoader().getResource("assets/" + HandsOnFishing.MOD_ID + "/" + path) != null;
    }
}
