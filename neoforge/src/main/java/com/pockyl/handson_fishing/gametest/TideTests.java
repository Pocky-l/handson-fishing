package com.pockyl.handson_fishing.gametest;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.compat.tide.TideBridge;
import com.pockyl.handson_fishing.compat.tide.TideRods;
import com.pockyl.handson_fishing.compat.tide.TideTackle;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.RetiredRods;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests that need Tide 2: its fish in vanilla's place at our hook, its sizes as our weights, its baits on our hook and a
 * catch on our rod in its journal. Registered only when it is installed ({@link #register}); {@code runGameTestServerTide} runs
 * these.
 */
@PrefixGameTestTemplate(false)
public final class TideTests {
    private TideTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (Tide.loaded()) {
            event.register(TideTests.class);
        }
    }

    /**
     * Rolled at a float, vanilla's fish come as Tide's fish of the spot, as often as Tide lets a fish come there: the test pool
     * lies deep underground, where Tide has junk, treasure and crates of its own (about one roll in six), and vanilla's junk is
     * not added to them.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void tideFishComeInVanillasPlace(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        int rolls = 2000;
        int fish = 0;
        int tide = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        for (int i = 0; i < rolls; i++) {
            List<ItemStack> loot = CatchRoll.roll(angler.tackle());
            if (loot.isEmpty() || !loot.get(0).is(ItemTags.FISHES)) {
                continue;
            }
            fish++;
            String id = BuiltInRegistries.ITEM.getKey(loot.get(0).getItem()).toString();
            kinds.merge(id, 1, Integer::sum);
            if (id.startsWith(Tide.MOD_ID + ":")) {
                tide++;
            }
        }
        angler.leave(helper);
        HandsOnFishing.LOGGER.info("Fish rolled with Tide in the test pool: {}", kinds);
        double share = fish / (double) rolls;
        check(helper, share > 0.7D && share < 0.92D, "a fish comes as often as with Tide's own hook: fish share " + share);
        check(helper, tide > fish / (Starcatcher.loaded() ? 10 : 4), "Tide's fish come in vanilla's place: " + kinds);
        helper.succeed();
    }

    /**
     * Tide's crates and its own treasure of the place come to our rod: a crate as its block's item that keeps its loot table (set
     * down and opened, it fills), and landed it counts for Tide's advancement.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void tideCratesAndTreasureCome(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        int crates = 0;
        String table = "";
        Map<String, Integer> others = new TreeMap<>();
        for (int i = 0; i < 3000; i++) {
            List<ItemStack> loot = CatchRoll.roll(angler.tackle());
            if (loot.isEmpty() || loot.get(0).is(ItemTags.FISHES)) {
                continue;
            }
            if (TideBridge.fishedCrate(loot.get(0))) {
                crates++;
                table = loot.get(0).get(DataComponents.CONTAINER_LOOT).lootTable().location().toString();
            } else {
                others.merge(BuiltInRegistries.ITEM.getKey(loot.get(0).getItem()).toString(), 1, Integer::sum);
            }
        }
        angler.leave(helper);
        HandsOnFishing.LOGGER.info("Besides fish with Tide in the test pool: {} crates ({}), {}", crates, table, others);
        check(helper, crates > 0 && table.startsWith(Tide.MOD_ID + ":chests/crates/"), "a crate comes with its loot table: " + crates + " " + table);
        check(helper, !others.isEmpty(), "Tide's junk and treasure of the underground come");
        helper.succeed();
    }

    /**
     * Tide's fish weigh by its sizes (a fish of {@code L} cm weighs {@code 0.01 L^3} grams): from its typical smallest to its
     * record. Vanilla's fish keep our own data's weights.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void tideFishWeighByTheirSize(GameTestHelper helper) {
        Item trout = Anglers.item(Tide.MOD_ID, "rainbow_trout");
        FishTraits.Weights weights = FishTraits.of(trout);
        check(helper, weights != null && FishTraits.known(trout), "Tide's rainbow trout has weights");
        // Tide's trout: typically 50 to 75 cm, the record 110 cm.
        check(helper, Math.abs(weights.min() - TideBridge.pounds(50.0D)) < 0.01D && Math.abs(weights.max() - TideBridge.pounds(110.0D)) < 0.01D,
                "50 cm to 110 cm: " + weights);
        check(helper, Math.abs(TideBridge.length(TideBridge.pounds(75.0D)) - 75.0D) < 0.1D, "a weight turns back into its length");
        check(helper, FishTraits.of(Items.COD) == FishTraits.all().get(Items.COD),
                "vanilla's cod keeps our data's weights");
        helper.succeed();
    }

    /** Tide's baits go on our hook as plain bait: the pull of bread. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void tideBaitsArePlainBait(GameTestHelper helper) {
        for (String name : List.of("bait", "lucky_bait", "magnetic_bait")) {
            ItemStack bait = new ItemStack(Anglers.item(Tide.MOD_ID, name));
            check(helper, Tackle.isBait(bait) && Tackle.baitLure(bait) == Tackle.baitLure(new ItemStack(Items.BREAD)),
                    "Tide's " + name + " is a plain bait");
        }
        helper.succeed();
    }

    /**
     * A fish of Tide's in the water (Tide's own entity, by the item's name) comes to our hook, is played and landed on our rod; it
     * lands with Tide's length from our weight and is written into the angler's Tide journal.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 1600)
    public static void tideCatchGoesInItsJournal(GameTestHelper helper) {
        Item perch = Anglers.item(Tide.MOD_ID, "yellow_perch");
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        AbstractFish wild = (AbstractFish) LiveFish.typeOf(perch).orElseThrow().create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(4.5D, 0.5D, 6.5D));
        wild.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        wild.setPersistenceRequired();
        helper.getLevel().addFreshEntity(wild);
        boolean[] came = {false};
        helper.runAfterDelay(5, () -> {
            TackleEntity tackle = angler.tackle();
            tackle.onLine().somethingComes(List.of(new ItemStack(perch)));
            LiveFish live = tackle.onLine().liveFish();
            came[0] = live != null && live.entity() == wild && LiveFish.itemOf(wild).is(perch);
            tackle.onLine().hook(List.of(new ItemStack(perch)), angler.rod());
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
            check(helper, came[0], "Tide's own perch in the pool came to the hook");
            ItemStack landed = ItemStack.EMPTY;
            for (ItemStack stack : player.getInventory().items) {
                if (stack.is(perch)) {
                    landed = stack;
                }
            }
            check(helper, !landed.isEmpty(), "the perch is in the inventory");
            double weight = Catches.weight(landed);
            double length = TideBridge.lengthOn(landed);
            check(helper, weight > 0.0D && Math.abs(length - TideBridge.length(weight)) < 0.05D,
                    "its length is its weight's: " + length + " cm for " + weight + " lb");
            check(helper, TideBridge.inJournal(player, perch), "and Tide's journal has it");
            angler.leave(helper);
        });
    }

    /**
     * Tide's rods and its angling table are retired: no recipe makes one, loot that gives one (Tide's own modifiers, which run
     * after ours, among it) gives our blank of the nearest material, and they are out of the creative tabs' list.
     */
    /**
     * A rod of Tide's in a world (and vanilla's, which Tide makes its own) is rebuilt as ours in the inventory: blank of its
     * material, its line, hook, bobber and one bait on our slots, the other baits given back.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void tideRodRebuiltInTheInventory(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        ItemStack baits = new ItemStack(Anglers.item(Tide.MOD_ID, "bait"), 3);
        player.getInventory().setItem(4, TideBridge.rodWith(Anglers.item(Tide.MOD_ID, "iron_fishing_rod"),
                new ItemStack(Anglers.item(Tide.MOD_ID, "golden_line")), new ItemStack(Anglers.item(Tide.MOD_ID, "fiery_hook")),
                new ItemStack(Anglers.item(Tide.MOD_ID, "red_bobber")), List.of(baits)));
        player.getInventory().setItem(5, new ItemStack(Items.FISHING_ROD));
        check(helper, TideRods.rebuildIn(player), "the rods were found");
        ItemStack rod = player.getInventory().getItem(4);
        check(helper, rod.getItem() instanceof RodItem && RodData.material(rod) == RodMaterial.IRON, "our iron blank in its slot");
        check(helper, RodTackle.line(rod).is(Anglers.item(Tide.MOD_ID, "golden_line"))
                && RodTackle.hookStack(rod).is(Anglers.item(Tide.MOD_ID, "fiery_hook"))
                && RodTackle.bobber(rod).is(Anglers.item(Tide.MOD_ID, "red_bobber")) && RodTackle.bait(rod).getCount() == 1,
                "its line, hook, bobber and one bait on our slots");
        check(helper, player.getInventory().countItem(Anglers.item(Tide.MOD_ID, "bait")) == 2, "the other two baits given back");
        ItemStack plain = player.getInventory().getItem(5);
        check(helper, plain.getItem() instanceof RodItem && RodTackle.line(plain).is(Items.STRING), "vanilla's rod, Tide's here, is ours");
        check(helper, !TideRods.rebuildIn(player), "nothing left to rebuild");
        helper.succeed();
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void tideRodsRetired(GameTestHelper helper) {
        RecipeManager recipes = helper.getLevel().getRecipeManager();
        Set<Item> retired = new HashSet<>();
        TideTackle.rods().keySet().forEach(id -> retired.add(BuiltInRegistries.ITEM.get(id)));
        TideTackle.retiredTackle().forEach(id -> retired.add(BuiltInRegistries.ITEM.get(id)));
        check(helper, retired.size() == 14 && !retired.contains(Items.AIR), "Tide's 13 rods and its angling table exist: " + retired.size());
        for (RecipeHolder<?> recipe : recipes.getRecipes()) {
            Item made = recipe.value().getResultItem(helper.getLevel().registryAccess()).getItem();
            check(helper, !retired.contains(made), "a recipe still makes " + made + ": " + recipe.id());
        }
        check(helper, recipes.byKey(ResourceLocation.tryParse("tide:stone_fishing_rod")).isEmpty(), "Tide's stone rod recipe is gone");
        check(helper, Tackle.isHook(new ItemStack(Anglers.item(Tide.MOD_ID, "fishing_hook")))
                && recipes.byKey(ResourceLocation.tryParse("tide:fishing_hook")).isPresent(), "its plain hook stays, and fits ours");

        ItemStack echo = RetiredRods.replacement(new ItemStack(Anglers.item(Tide.MOD_ID, "echo_fishing_rod")));
        check(helper, echo != null && echo.is(FishingItems.ROD.get()) && RodData.material(echo) == RodMaterial.DIAMOND,
                "Tide's echo rod in loot is our diamond blank: " + echo);
        check(helper, RetiredRods.material(Anglers.item(Tide.MOD_ID, "stone_fishing_rod")) == RodMaterial.WOODEN
                && RetiredRods.stacks().stream().anyMatch(stack -> stack.is(Anglers.item(Tide.MOD_ID, "midas_fishing_rod"))),
                "its rods count as retired");

        // The elder guardian's drop: Tide's modifier adds its prismarine rod half the time, after ours ran.
        int ours = 0;
        for (int i = 0; i < 40; i++) {
            LootContext context = new LootContext.Builder(new LootParams.Builder(helper.getLevel()).create(LootContextParamSets.EMPTY))
                    .create(Optional.empty());
            ObjectArrayList<ItemStack> loot = CommonHooks.modifyLoot(ResourceLocation.tryParse("minecraft:entities/elder_guardian"),
                    new ObjectArrayList<>(), context);
            for (ItemStack stack : loot) {
                check(helper, !retired.contains(stack.getItem()), "a Tide rod left in the loot: " + stack);
                if (stack.is(FishingItems.ROD.get()) && RodData.material(stack) == RodMaterial.IRON) {
                    ours++;
                }
            }
        }
        check(helper, ours > 0, "Tide's prismarine rod came as our iron blank");
        helper.succeed();
    }

    /** Tide's hooks, lines, bobbers and baits go on our rod's slots, each with its stats in our balance. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void tideTackleFitsOurSlots(GameTestHelper helper) {
        check(helper, Tackle.fits(RodTackle.HOOK, tide("fishing_hook")) && Tackle.hook(tide("fishing_hook")) == HookKind.IRON,
                "Tide's fishing hook is our iron hook");
        check(helper, Tackle.fits(RodTackle.HOOK, tide("fiery_hook"))
                && TackleTable.of(tide("fiery_hook")).features().contains(TideTackle.WARMS), "the fiery hook warms the water");
        check(helper, TackleTable.of(tide("twilight_hook")).features().contains(TideTackle.TWILIGHT), "the twilight hook turns the hours");
        check(helper, Tackle.fits(RodTackle.HOOK, tide("lavaproof_hook"))
                && TackleTable.of(tide("lavaproof_hook")).features().contains(TackleTable.LAVA), "the lavaproof hook goes on and fishes lava");
        check(helper, Tackle.fits(RodTackle.HOOK, tide("void_hook"))
                && TackleTable.of(tide("void_hook")).features().contains(TackleTable.AIR), "the void hook goes on and hangs in the air");
        for (String line : List.of("fishing_line", "copper_line", "iron_line", "golden_line", "diamond_line")) {
            check(helper, Tackle.fits(RodTackle.LINE, tide(line)), "Tide's " + line + " is a line");
        }
        check(helper, TackleTable.of(tide("golden_line")).get(Stat.LUCK) == 1, "the golden line keeps its luck");
        check(helper, TackleTable.of(tide("fishing_line")).isEmpty(), "its plain line is plain");
        for (String bobber : List.of("red_bobber", "duck_bobber", "feather_bobber", "apple_bobber", "netherite_bobber")) {
            check(helper, Tackle.fits(RodTackle.BOBBER, tide(bobber)), "Tide's " + bobber + " is a float");
        }
        check(helper, TackleTable.of(tide("feather_bobber")).equals(TackleTable.of(new ItemStack(FishingItems.QUILL_FLOAT.get()))),
                "the feather bobber is our quill");
        check(helper, TackleTable.of(tide("red_bobber")).isEmpty(), "a dyed bobber is plain");
        check(helper, TackleTable.of(tide("lucky_bait")).get(Stat.LUCK) == 1 && TackleTable.of(tide("abyss_bait")).get(Stat.TROPHY) == 1,
                "its baits have their stats");
        helper.succeed();
    }

    /** Tide's tackle on our rod is drawn with our parts: its hook's own model, its line's colour, its bobber's float and colour. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void tidePartsDrawn(GameTestHelper helper) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        var tackle = RodTackle.slots(rod);
        tackle.setStackInSlot(RodTackle.HOOK, tide("permafrost_hook"));
        tackle.setStackInSlot(RodTackle.BAIT, tide("bait"));
        tackle.setStackInSlot(RodTackle.LINE, tide("copper_line"));
        tackle.setStackInSlot(RodTackle.BOBBER, tide("golden_apple_bobber"));
        RodParts parts = RodParts.of(rod);
        check(helper, parts != null && "tide_permafrost".equals(parts.hook()) && parts.bait() == Anglers.item(Tide.MOD_ID, "bait"),
                "its hook and bait: " + parts);
        check(helper, parts.lineColor() == 0xCC6E2B, String.format("a copper line: %06X", parts.lineColor()));
        check(helper, TideTackle.APPLE.equals(parts.floatKind()) && parts.bobberColor() == 0xF5C62E,
                "a golden apple float: " + parts.floatKind() + String.format(" %06X", parts.bobberColor()));
        tackle.setStackInSlot(RodTackle.BOBBER, tide("cyan_bobber"));
        RodParts cyan = RodParts.of(rod);
        check(helper, cyan.floatKind().equals(TideTackle.DYED) && cyan.bobberColor() == DyeRamps.dyeColor(DyeColor.CYAN),
                "a dyed bobber is Tide's white bobber with the band in its dye");
        // Every bobber of Tide's on the rod looks as its item does: a float model of its own (ours only for the same duck), shipped.
        for (String path : TideTackle.bobberPaths()) {
            tackle.setStackInSlot(RodTackle.BOBBER, tide(path));
            String kind = RodParts.of(rod).floatKind();
            boolean own = path.equals("duck_bobber") ? kind.equals("duck") : TideTackle.FLOAT_MODELS.contains(kind);
            check(helper, own && HandsOnFishing.class.getResource("/assets/handson_fishing/models/item/rod/float/" + kind + ".json") != null,
                    path + " is drawn as " + kind);
        }
        // Its baits as what is in their tins: the special ones each a lump of its own, the plain bait ours.
        for (String bait : List.of("bait", "lucky_bait", "magnetic_bait", "incandescent_bait", "abyss_bait")) {
            String model = TideTackle.baitModel(bait);
            check(helper, (bait.equals("bait") == model.equals(TideTackle.BAIT_MODEL))
                    && HandsOnFishing.class.getResource("/assets/handson_fishing/models/item/rod/bait/" + model + ".json") != null,
                    bait + " is drawn as " + model);
        }
        RodParts retired = RodParts.of(tide("golden_fishing_rod"));
        check(helper, retired != null && retired.material() == RodMaterial.GOLD, "a Tide rod of an old world looks as our golden blank");
        helper.succeed();
    }

    /** The fiery hook warms the water Tide reads for its fish by a quarter, the permafrost hook cools it, as on Tide's own hook. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void tideHooksChangeTheWater(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        ItemStack plain = new ItemStack(FishingItems.ROD.get());
        ItemStack fiery = plain.copy();
        RodTackle.slots(fiery).setStackInSlot(RodTackle.HOOK, tide("fiery_hook"));
        ItemStack cold = plain.copy();
        RodTackle.slots(cold).setStackInSlot(RodTackle.HOOK, tide("permafrost_hook"));
        float base = TideBridge.temperature(helper.getLevel(), pos, plain);
        float warmer = TideBridge.temperature(helper.getLevel(), pos, fiery);
        float colder = TideBridge.temperature(helper.getLevel(), pos, cold);
        check(helper, Math.abs(Math.min(1.0F, base + 0.25F) - warmer) < 1.0E-4F && Math.abs(Math.max(-1.0F, base - 0.25F) - colder) < 1.0E-4F,
                "warmer " + warmer + ", colder " + colder + " than " + base);
        helper.succeed();
    }

    /** With Tide's lavaproof hook our float comes down on lava and lies at its surface, as on water. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 120)
    public static void tideLavaproofHookRidesLava(GameTestHelper helper) {
        LavaTests.floatRidesLava(helper, tide("lavaproof_hook"));
    }

    /** Rolled on lava with its lavaproof hook, the fish that come are Tide's lava fish of the spot; junk is its lava junk. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void tideLavaFishComeOnLava(GameTestHelper helper) {
        Anglers.Out angler = LavaTests.onLava(helper, tide("lavaproof_hook"));
        int rolls = 500;
        int fish = 0;
        Map<String, Integer> kinds = new TreeMap<>();
        for (int i = 0; i < rolls; i++) {
            for (ItemStack stack : CatchRoll.roll(angler.tackle())) {
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                kinds.merge(id, 1, Integer::sum);
                if (stack.is(ItemTags.FISHES)) {
                    fish++;
                    check(helper, id.startsWith(Tide.MOD_ID + ":") || Starcatcher.loaded() && id.startsWith(Starcatcher.MOD_ID + ":"),
                            "a fish not of Tide's lava: " + id);
                }
            }
        }
        angler.leave(helper);
        HandsOnFishing.LOGGER.info("Rolled on lava with Tide: {}", kinds);
        // Starcatcher's have an equal share, and its lava crabs are no fish to the tag.
        check(helper, fish > rolls / (Starcatcher.loaded() ? 4 : 2), "Tide's lava fish come: " + kinds);
        check(helper, !kinds.containsKey("minecraft:cod") && !kinds.containsKey("minecraft:salmon"), "no fish of the water: " + kinds);
        helper.succeed();
    }

    /**
     * Tide's void hook in the End, fished as a player fishes it: cast from an island's edge out over the void, the float hangs in
     * the air at the line's end, only Tide's fish of the End's void come to it, and one bites, is fought and landed.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", timeoutTicks = 1600)
    public static void tideVoidHookFishesTheEnd(GameTestHelper helper) {
        ServerLevel end = helper.getLevel().getServer().getLevel(Level.END);
        // A ledge of end stone in the void between the dragon's island and the outer ones: nothing under the cast.
        BlockPos edge = new BlockPos(400, 60, 400);
        // The test's player loads no chunks around it: the ones the cast flies over are kept ticking for the test.
        for (int x = -1; x <= 3; x++) {
            for (int z = -1; z <= 1; z++) {
                end.setChunkForced((edge.getX() >> 4) + x, (edge.getZ() >> 4) + z, true);
            }
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                end.setBlockAndUpdate(edge.offset(x, 0, z), Blocks.END_STONE.defaultBlockState());
            }
        }
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        player.teleportTo(end, edge.getX() + 1.3D, edge.getY() + 1.0D, edge.getZ() + 0.5D, -90.0F, -10.0F);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        RodTackle.slots(rod).setStackInSlot(RodTackle.HOOK, tide("void_hook"));
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(end, player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null) {
            helper.fail("The rod cast nothing in the End");
            return;
        }
        Anglers.Out angler = new Anglers.Out(player, tackle);
        Item[] hooked = {null};
        helper.onEachTick(() -> {
            if (hooked[0] == null) {
                if (tackle.isRemoved() || tackle.state() == TackleState.GROUND) {
                    helper.fail("The void hook did not hang over the void: " + tackle.state() + " at " + tackle.position());
                    return;
                }
                if (!tackle.aloft() || tackle.state() != TackleState.WAIT) {
                    return;
                }
                hooked[0] = voidBite(helper, angler);
                return;
            }
            if (!tackle.isRemoved() && tackle.state().fighting() && tackle.state() != TackleState.LIFT
                    && !tackle.onLine().fight().locked()) {
                angler.reel();
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(hooked[0] != null && tackle.isRemoved(), "still fishing: " + tackle.state() + " at " + tackle.position()
                    + (end.isPositionEntityTicking(tackle.blockPosition()) ? "" : ", its chunk not ticking"));
            ItemStack landed = ItemStack.EMPTY;
            for (ItemStack stack : player.getInventory().items) {
                if (stack.is(hooked[0])) {
                    landed = stack;
                }
            }
            check(helper, !landed.isEmpty() && Catches.weight(landed) > 0.0D, "the void fish is landed, weighed: " + landed);
            angler.leave(helper);
            for (int x = -1; x <= 3; x++) {
                for (int z = -1; z <= 1; z++) {
                    end.setChunkForced((edge.getX() >> 4) + x, (edge.getZ() >> 4) + z, false);
                }
            }
        });
    }

    /**
     * Rolls at the hung void hook: only Tide's void fish come there, and a fish of them that comes to a beginner bites, unseen,
     * and is hooked. The fish hooked.
     */
    private static Item voidBite(GameTestHelper helper, Anglers.Out angler) {
        TackleEntity tackle = angler.tackle();
        Map<String, Integer> kinds = new TreeMap<>();
        ItemStack bites = ItemStack.EMPTY;
        int rolls = 200;
        int fish = 0;
        for (int i = 0; i < rolls; i++) {
            for (ItemStack stack : CatchRoll.roll(tackle)) {
                String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                kinds.merge(id, 1, Integer::sum);
                if (Starcatcher.loaded() && id.startsWith(Starcatcher.MOD_ID + ":")) {
                    // Its fish of the air have an equal share here.
                    continue;
                }
                if (stack.is(ItemTags.FISHES)) {
                    fish++;
                    check(helper, id.startsWith(Tide.MOD_ID + ":"), "a fish not of Tide's void: " + id);
                    if (bites.isEmpty() && CatchRoll.comes(stack.getItem(), angler.player())) {
                        bites = stack.copyWithCount(1);
                    }
                }
            }
        }
        HandsOnFishing.LOGGER.info("Rolled over the End's void with Tide's void hook at {}: {}", tackle.position(), kinds);
        check(helper, fish > rolls / (Starcatcher.loaded() ? 4 : 2), "Tide's void fish come: " + kinds);
        check(helper, !bites.isEmpty(), "a void fish comes to a beginner: " + kinds);
        tackle.onLine().trusting();
        tackle.onLine().somethingComes(List.of(bites));
        check(helper, tackle.onLine().liveFish() == null && tackle.state() == TackleState.NIBBLE,
                "a void fish bites unseen: " + tackle.state());
        tackle.onLine().hook(List.of(bites), angler.rod());
        return bites.getItem();
    }

    private static ItemStack tide(String path) {
        return new ItemStack(Anglers.item(Tide.MOD_ID, path));
    }
}
