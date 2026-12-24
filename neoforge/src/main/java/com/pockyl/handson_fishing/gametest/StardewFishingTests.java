package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.bonker.stardewfishing.common.init.SFComponentTypes;
import com.bonker.stardewfishing.common.items.LegendaryCatch;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.StardewFishing;
import com.pockyl.handson_fishing.compat.stardew.StardewTackle;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.pockyl.handson_fishing.gametest.FightTests.check;
import static com.pockyl.handson_fishing.gametest.FightTests.id;

/**
 * The game tests that need Stardew Fishing: its bobbers on our float slot, its treasure chests with a good fish landed on our rod,
 * its fish. Registered only when it is installed ({@link #register}); {@code runGameTestServerStardewFishing} runs these.
 */
@PrefixGameTestTemplate(false)
public final class StardewFishingTests {
    private static final String BATCH = "stardew_fishing";
    private static final String NS = StardewFishing.MOD_ID;
    /** What each bobber gives, in points. */
    private static final Map<String, Map<Stat, Integer>> BOBBERS = Map.of(
            "trap_bobber", Map.of(Stat.COMFORT, 2, Stat.CAST, -1),
            "cork_bobber", Map.of(Stat.COMFORT, 1, Stat.CAST, 1, Stat.SENSITIVITY, -1),
            "sonar_bobber", Map.of(Stat.SENSITIVITY, 2, Stat.STEALTH, -1),
            "treasure_bobber", Map.of(Stat.STEALTH, -1),
            "quality_bobber", Map.of(Stat.TROPHY, 1, Stat.CAST, -1));

    private StardewFishingTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (StardewFishing.loaded()) {
            event.register(StardewFishingTests.class);
        }
    }

    /** Every bobber goes on the float slot, gives its stats, is drawn as the classic float in its own colour, and keeps a dye. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = BATCH, timeoutTicks = 20)
    public static void stardewBobbersFit(GameTestHelper helper) {
        BOBBERS.forEach((name, points) -> {
            ItemStack bobber = bobber(name);
            check(helper, !bobber.isEmpty(), name + " exists");
            ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, false);
            check(helper, RodSlots.tackle(rod).mayPlace(RodSlots.BOBBER, bobber), "the float slot takes " + name);
            RodSlots.tackle(rod).set(RodSlots.BOBBER, bobber);
            TackleTable.Part part = TackleTable.of(bobber);
            check(helper, part.points().equals(points), name + " gives " + part.points());
            check(helper, part.features().equals(name.startsWith("treasure") ? List.of(StardewTackle.CHESTS) : List.of()), name + " says " + part.features());
            RodParts look = RodParts.of(rod);
            check(helper, look != null && look.bobber() && ("stardew_" + name.replace("_bobber", "")).equals(look.floatKind())
                    && StardewTackle.FLOAT_MODELS.contains(look.floatKind())
                    && look.bobberColor() == StardewTackle.floatColor(bobber, -1), name + " is drawn: " + look);
            ItemStack blue = DyedItemColor.applyDyes(bobber, List.of((DyeItem) Items.BLUE_DYE));
            RodSlots.tackle(rod).set(RodSlots.BOBBER, blue);
            check(helper, RodParts.of(rod).bobberColor() == DyeRamps.dyeColor(DyeColor.BLUE), name + " dyed blue is drawn blue");
        });
        helper.succeed();
    }

    /** The chance: the setting and the attribute, more with luck on the rod and with the treasure bobber (not under a spoon). */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = BATCH, timeoutTicks = 20)
    public static void stardewChestChance(GameTestHelper helper) {
        Player angler = helper.makeMockPlayer(GameType.SURVIVAL);
        double plain = StardewFishing.chestChance(angler, rodWith("trap_bobber"));
        near(helper, plain, 0.15D, "the setting alone");
        near(helper, StardewFishing.goldenChance(angler), 0.1D, "the golden setting alone");
        ItemStack treasure = rodWith("treasure_bobber");
        near(helper, StardewFishing.chestChance(angler, treasure), plain + 0.05D, "the treasure bobber");
        RodData.setLure(treasure, new ItemStack(Anglers.item(HandsOnFishing.MOD_ID, "iron_spoon")));
        near(helper, StardewFishing.chestChance(angler, treasure), plain, "a spoon in the bobber's place");
        ItemStack lucky = Anglers.rod(RodMaterial.WOODEN, true, false);
        RodSlots.tackle(lucky).set(RodSlots.BOBBER, new ItemStack(FishingItems.DUCK_FLOAT.get()));
        lucky.enchant(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA), 3);
        near(helper, StardewFishing.chestChance(angler, lucky), plain + 4 * 0.021D, "Luck of the Sea III and the lucky duck");
        force(helper, angler, "treasure_chance_bonus", 0.5D);
        force(helper, angler, "golden_chest_bonus", 0.25D);
        near(helper, StardewFishing.chestChance(angler, rodWith("trap_bobber")), plain + 0.5D, "the angler's attribute");
        near(helper, StardewFishing.goldenChance(angler), 0.35D, "the golden attribute");
        helper.succeed();
    }

    /** A chest that always comes comes with two stars and more, never under them; its loot is there and a golden one holds more. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = BATCH, timeoutTicks = 40)
    public static void stardewChestLoot(GameTestHelper helper) {
        Player angler = helper.makeMockPlayer(GameType.SURVIVAL);
        force(helper, angler, "treasure_chance_bonus", 1.0D);
        ItemStack rod = rodWith("trap_bobber");
        RandomSource random = RandomSource.create(7L);
        for (int stars = 0; stars <= Catches.MAX_STARS; stars++) {
            for (int i = 0; i < 20; i++) {
                StardewFishing.Chest chest = StardewFishing.chest(helper.getLevel(), angler, rod, stars, random);
                check(helper, stars < 2 == chest.isEmpty(), stars + " stars: " + chest);
            }
        }
        int plain = 0;
        int golden = 0;
        for (int i = 0; i < 300; i++) {
            plain += StardewFishing.loot(helper.getLevel(), false, random).size();
            golden += StardewFishing.loot(helper.getLevel(), true, random).size();
        }
        check(helper, plain >= 300 && golden > plain * 1.8D, "a golden chest holds more: " + golden + " stacks against " + plain);
        for (boolean gold : new boolean[] {false, true}) {
            SoundEvent sound = StardewFishing.chestSound(gold);
            check(helper, sound != null, "a chest has its sound, golden " + gold);
        }
        helper.succeed();
    }

    /** A cod of two stars or more landed on our rod brings the chest's loot with it. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 100)
    public static void stardewChestWithGoodFish(GameTestHelper helper) {
        lands(helper, Items.COD, true, true);
    }

    /** A cod of one star brings none, however sure the chest. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 100)
    public static void stardewNoChestWithSmallFish(GameTestHelper helper) {
        lands(helper, Items.COD, false, false);
    }

    /** Nor does a boot. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 100)
    public static void stardewNoChestWithJunk(GameTestHelper helper) {
        lands(helper, Items.LEATHER_BOOTS, false, false);
    }

    /** A legendary fish landed on our rod has the note of who caught it. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = BATCH, timeoutTicks = 20)
    public static void stardewLegendaryNote(GameTestHelper helper) {
        Player angler = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack legend = new ItemStack(Anglers.item(NS, "goliath_grouper"));
        check(helper, legend.is(ItemTags.FISHES) && Catches.maxWeight(legend.getItem()) > 0.0D, "a legendary fish is a fish we weigh");
        StardewFishing.landed(angler, legend);
        LegendaryCatch note = legend.get(SFComponentTypes.LEGENDARY_CATCH.get());
        check(helper, note != null && angler.getScoreboardName().equals(note.player()), "noted: " + note);
        ItemStack cod = new ItemStack(Items.COD);
        StardewFishing.landed(angler, cod);
        check(helper, !cod.has(SFComponentTypes.LEGENDARY_CATCH.get()), "a cod has no note");
        helper.succeed();
    }

    /** With its fishing table in place of vanilla's, open water gives fish and junk and no treasure: treasure comes in its chests. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 40)
    public static void stardewTableHasNoTreasure(GameTestHelper helper) {
        LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
        FishingHook hook = new FishingHook(
                EntityType.FISHING_BOBBER, helper.getLevel()) {
            @Override
            public boolean isOpenWaterFishing() {
                return true;
            }
        };
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(new Vec3(5.5D, 1.9D, 5.5D)))
                .withParameter(LootContextParams.TOOL, Anglers.rod(RodMaterial.WOODEN, true, true))
                .withParameter(LootContextParams.THIS_ENTITY, hook).withLuck(3.0F).create(LootContextParamSets.FISHING);
        Map<Item, Integer> caught = new HashMap<>();
        for (int i = 0; i < 2000; i++) {
            table.getRandomItems(params).forEach(stack -> caught.merge(stack.getItem(), 1, Integer::sum));
        }
        HandsOnFishing.LOGGER.info("The fishing table with Stardew Fishing, 2000 rolls: {}", caught);
        for (Item treasure : List.of(Items.NAME_TAG, Items.SADDLE, Items.NAUTILUS_SHELL, Items.ENCHANTED_BOOK)) {
            check(helper, !caught.containsKey(treasure), "no treasure in it: " + caught);
        }
        check(helper, caught.getOrDefault(Items.COD, 0) > 500, "fish are: " + caught);
        helper.succeed();
    }

    /** {@code kind} landed by an angler whose chests always come; {@code big}: over the least weight of two stars, else under it. */
    private static void lands(GameTestHelper helper, Item kind, boolean big, boolean chest) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        force(helper, player, "treasure_chance_bonus", 1.0D);
        if (big) {
            // Big fish come to a master, even in this small pool.
            AnglerProgress.of(player).setXp(AnglerProgress.xpFor(AnglerProgress.MAX_LEVEL));
            AnglerProgress.of(player).passGates(AnglerProgress.MAX_LEVEL);
        }
        // The weight is rolled as the hook is set: set until it is the size asked for.
        for (int i = 0; i < 500; i++) {
            angler.tackle().onLine().hook(List.of(new ItemStack(kind)), angler.rod());
            if (Catches.maxWeight(kind) <= 0.0D || Catches.stars(angler.tackle().size(), false) >= 2 == big) {
                break;
            }
        }
        check(helper, Catches.stars(angler.tackle().size(), false) >= 2 == big, "the size asked for: " + angler.tackle().size());
        int before = stacks(player);
        angler.tackle().to(TackleState.LIFT);
        helper.runAfterDelay(24, () -> {
            if (!angler.tackle().isRemoved()) {
                angler.use();
            }
        });
        helper.runAfterDelay(80, () -> {
            check(helper, angler.tackle().isRemoved() && player.getInventory().countItem(kind) >= 1, "it was landed");
            int more = stacks(player) - before - 1;
            check(helper, chest ? more >= 1 : more == 0, "stacks besides the catch: " + more + " in " + player.getInventory().items);
            angler.leave(helper);
            helper.succeed();
        });
    }

    private static int stacks(Player player) {
        int stacks = 0;
        for (ItemStack stack : player.getInventory().items) {
            // The journal is given to a new angler on a tick of its own.
            stacks += stack.isEmpty() || stack.is(FishingItems.JOURNAL.get()) ? 0 : 1;
        }
        return stacks;
    }

    private static ItemStack bobber(String name) {
        return new ItemStack(Anglers.item(NS, name));
    }

    private static ItemStack rodWith(String bobber) {
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, false);
        RodTackle.slots(rod).setStackInSlot(RodTackle.BOBBER, bobber(bobber));
        return rod;
    }

    private static void force(GameTestHelper helper, LivingEntity angler, String name, double value) {
        Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(id(NS, name)).orElse(null);
        check(helper, attribute != null && angler.getAttribute(attribute) != null, "an angler has " + name);
        angler.getAttribute(attribute).setBaseValue(value);
    }

    private static void near(GameTestHelper helper, double is, double wanted, String what) {
        check(helper, Math.abs(is - wanted) < 1.0E-4D, what + ": " + is + ", not " + wanted);
    }
}
