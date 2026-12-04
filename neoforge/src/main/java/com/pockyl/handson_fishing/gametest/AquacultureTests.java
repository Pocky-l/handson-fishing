package com.pockyl.handson_fishing.gametest;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.life.FishMind;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.rod.Dyes;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Tackle;

import java.util.ArrayList;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests that need Aquaculture: its fish, rods, tackle and fillets. Registered only when it is installed
 * ({@link #register}), so the run without it counts only the tests that run there; {@code runGameTestServerAqua} runs these.
 */
@PrefixGameTestTemplate(false)
public final class AquacultureTests {
    private AquacultureTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (Aquaculture.loaded()) {
            event.register(AquacultureTests.class);
            event.register(FilletTests.class);
        }
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void partsFromAquaculture(GameTestHelper helper) {
        RodTests.partsFromAquaculture(helper);
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void aquacultureRodsKeepTheirBobber(GameTestHelper helper) {
        RodTests.aquacultureRodsKeepTheirBobber(helper);
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 20)
    public static void experienceWaitsAtGate(GameTestHelper helper) {
        ExperienceTests.experienceWaitsAtGate(helper);
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 100)
    public static void bigFishKeepAway(GameTestHelper helper) {
        AnglerTests.bigFishKeepAway(helper);
    }

    /**
     * A rod built while the mod ran on Aquaculture's rods kept its parts in Aquaculture's {@code rod_inventory}: they are read
     * from there, and the first change moves them into ours.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    @SuppressWarnings("unchecked")
    public static void oldRodKeepsItsParts(GameTestHelper helper) {
        var old = (net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents>)
                net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath("aquaculture",
                        "rod_inventory"));
        ItemStack rod = new ItemStack(com.pockyl.handson_fishing.registry.FishingItems.ROD.get());
        rod.set(old, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(
                new ItemStack(Anglers.item("aquaculture", "gold_hook")), ItemStack.EMPTY, new ItemStack(Anglers.item("aquaculture", "fishing_line")),
                ItemStack.EMPTY)));
        check(helper, "gold".equals(RodTackle.hook(rod).name()) && !RodTackle.line(rod).isEmpty(), "the old rod has its hook and line");
        RodTackle.slots(rod).setStackInSlot(RodTackle.BOBBER, new ItemStack(Anglers.item("aquaculture", "bobber")));
        check(helper, !rod.has(old) && rod.has(com.pockyl.handson_fishing.registry.FishingComponents.TACKLE.get())
                && "gold".equals(RodTackle.hook(rod).name()) && !RodTackle.bobber(rod).isEmpty(), "a change moves them all into ours");
        helper.succeed();
    }

    /**
     * While Aquaculture is installed, an old rod's parts and an old fish's weight in a player's inventory move into our components
     * at once (not only on the first change): removing Aquaculture afterwards loses neither.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    @SuppressWarnings("unchecked")
    public static void oldDataMovesAtOnce(GameTestHelper helper) {
        var oldTackle = (net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents>)
                net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath("aquaculture", "rod_inventory"));
        var oldWeight = (net.minecraft.core.component.DataComponentType<Float>)
                net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath("aquaculture", "fish_weight"));
        net.minecraft.world.entity.player.Player player = Anglers.onBank(helper, false);
        ItemStack rod = new ItemStack(com.pockyl.handson_fishing.registry.FishingItems.ROD.get());
        rod.set(oldTackle, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(
                new ItemStack(Anglers.item("aquaculture", "gold_hook")), ItemStack.EMPTY, new ItemStack(Anglers.item("aquaculture", "fishing_line")),
                ItemStack.EMPTY)));
        ItemStack fish = new ItemStack(net.minecraft.world.item.Items.COD);
        fish.set(oldWeight, 3.5F);
        player.getInventory().setItem(0, rod);
        player.getInventory().setItem(1, fish);
        com.pockyl.handson_fishing.compat.OldAquacultureData.move(player.getInventory());
        check(helper, !rod.has(oldTackle) && rod.has(com.pockyl.handson_fishing.registry.FishingComponents.TACKLE.get())
                && "gold".equals(RodTackle.hook(rod).name()) && !RodTackle.line(rod).isEmpty(), "the old rod's parts are ours at once");
        Float weight = fish.get(com.pockyl.handson_fishing.registry.FishingComponents.FISH_WEIGHT.get());
        check(helper, weight != null && Math.abs(weight - 3.5F) < 0.001F && fish.has(oldWeight),
                "the old fish's weight is ours too, Aquaculture's kept: " + weight);
        helper.succeed();
    }

    /**
     * Aquaculture's tackle on our rod: its undyed line is pale, its hooks and baits go on, its bobber is the classic float, and
     * the blank unlocks its line, bobber and hook.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void aquacultureTackle(GameTestHelper helper) {
        ItemStack line = new ItemStack(Anglers.item("aquaculture", "fishing_line"));
        check(helper, Dyes.color(line) == DyeRamps.UNDYED_LINE, "Aquaculture's undyed line is pale");
        check(helper, Tackle.isLine(line), "its line is a line");
        ItemStack bobber = new ItemStack(Anglers.item("aquaculture", "bobber"));
        check(helper, Tackle.isBobber(bobber) && FloatItem.DEFAULT_KIND.equals(FloatItem.kindOf(bobber)), "its bobber is the classic float");
        for (String name : List.of("iron", "gold", "diamond", "light", "heavy", "double", "redstone", "note", "nether_star")) {
            ItemStack hook = new ItemStack(Anglers.item("aquaculture", name + "_hook"));
            check(helper, name.equals(Tackle.hook(hook).name()), "its " + name + " hook is a hook: " + Tackle.hook(hook));
        }
        check(helper, Tackle.hook(new ItemStack(Anglers.item("aquaculture", "double_hook"))).doubleCatch() > 0.0D, "the double hook catches two");
        for (String name : List.of("worm", "leech", "minnow")) {
            ItemStack bait = new ItemStack(Anglers.item("aquaculture", name));
            check(helper, Tackle.isBait(bait) && Tackle.baitLure(bait) > 0, "its " + name + " is a bait that brings fish sooner");
        }
        AdvancementHolder unlock = helper.getLevel().getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(HandsOnFishing.MOD_ID,
                "recipes/equipment/aquaculture_tackle"));
        check(helper, unlock != null && unlock.value().rewards().recipes().contains(ResourceLocation.fromNamespaceAndPath("aquaculture", "fishing_line")),
                "the blank unlocks Aquaculture's line, bobber and hook");
        check(helper, RodTackle.SIZE == 4, "four tackle slots, as Aquaculture's rods have");
        helper.succeed();
    }

    /** A carp in mid-water goes down to the bottom and grubs there, its pecks counted. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 200, batch = LifeTests.BATCH)
    public static void carpFeedsAtTheBottom(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        AbstractFish carp = LifeTests.fish(helper, "carp", 5.5D, 5.5D);
        carp.moveTo(carp.getX(), helper.absoluteVec(new Vec3(0.0D, 1.0D, 0.0D)).y, carp.getZ());
        FishMind.of(carp).wantFeed();
        double floor = helper.absoluteVec(new Vec3(0.0D, 0.0D, 0.0D)).y;
        helper.succeedWhen(() -> {
            check(helper, FishMind.of(carp).lastFeed() > 0L, "no peck yet");
            check(helper, carp.getY() < floor + 0.3D, "it pecked away from the bottom: " + (carp.getY() - floor));
            LifeTests.leave(helper, player);
        });
    }

    /** A muskellunge dashes into a school of perch: every perch darts off. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 300, batch = LifeTests.BATCH)
    public static void predatorDashScattersSchool(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        List<AbstractFish> perch = new ArrayList<>();
        perch.add(LifeTests.fish(helper, "perch", 7.0D, 7.0D));
        perch.add(LifeTests.fish(helper, "perch", 7.8D, 7.2D));
        perch.add(LifeTests.fish(helper, "perch", 7.2D, 7.9D));
        AbstractFish muskellunge = LifeTests.fish(helper, "muskellunge", 2.0D, 2.0D);
        FishMind.of(muskellunge).wantHunt();
        helper.succeedWhen(() -> {
            long hunt = FishMind.of(muskellunge).lastHunt();
            check(helper, hunt > 0L, "no dash yet");
            for (AbstractFish one : perch) {
                FishMind mind = FishMind.of(one);
                check(helper, mind.lastStartle() >= hunt || mind.lastLeap() >= hunt, "a perch did not dart off");
            }
            LifeTests.leave(helper, player);
        });
    }
}
