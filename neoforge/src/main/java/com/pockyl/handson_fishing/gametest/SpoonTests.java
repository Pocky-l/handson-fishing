package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;

/**
 * Spoons: they cast a third further than a float off the same reel, take only predators, bite only while they are reeled, and the
 * held reel never hooks a fish that hit one (a fresh click does). They never go on a pole.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpoonTests {
    /** Ticks into the flight the casts are compared at. */
    private static final int FLOWN = 10;

    private SpoonTests() {
    }

    /**
     * From the same look a spoon flies a third further than a float off the same reel: measured ten ticks into each flight, while
     * both are still in the air (the drag is the same, so the way flown keeps the ratio of the speeds).
     */
    // 1.21.1: a batch of its own, so that no other test's structure (or its barrier walls) stands in the casts' way.
    @GameTest(template = "empty", timeoutTicks = 120, batch = "spoon_cast")
    public static void spoonCastsFurther(GameTestHelper helper) {
        Anglers.open(helper);
        Player floatAngler = caster(helper, 1.5D, Anglers.rod(RodMaterial.WOODEN, true, true));
        Player spoonAngler = caster(helper, 4.5D, spoonRod(true, FishingItems.COPPER_SPOON.get().getDefaultInstance()));
        TackleEntity floating = AnglerLink.of(floatAngler);
        TackleEntity spoon = AnglerLink.of(spoonAngler);
        if (floating == null || spoon == null) {
            helper.fail("A rod cast nothing");
            return;
        }
        check(helper, spoon.spoon() && !spoon.floats() && !floating.spoon(), "the spoon rod casts a spoon, the other a float");
        double[] flown = {0.0D, 0.0D};
        helper.onEachTick(() -> {
            if (floating.flight() != null && floating.flight().age() == FLOWN && flown[0] == 0.0D) {
                flown[0] = floating.position().subtract(floatAngler.position()).horizontalDistance();
            }
            if (spoon.flight() != null && spoon.flight().age() == FLOWN && flown[1] == 0.0D) {
                flown[1] = spoon.position().subtract(spoonAngler.position()).horizontalDistance();
            }
        });
        helper.runAfterDelay(60, () -> {
            double ratio = flown[1] / Math.max(0.01D, flown[0]);
            check(helper, flown[0] > 3.0D && ratio > 1.25D && ratio < 1.42D, "a spoon flies a third further: " + flown[1] + " against "
                    + flown[0]);
            floating.discard();
            spoon.discard();
            helper.succeed();
        });
    }

    /** What comes for a spoon is always a predator, never junk or another fish; the plain roll gives others too. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void spoonRollsPredators(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = spoonRod(true, FishingItems.IRON_SPOON.get().getDefaultInstance());
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        TackleEntity tackle = TackleEntity.placed(player, rod, helper.absoluteVec(new Vec3(5.5D, 1.0D, 5.5D)), TackleState.SPOON);
        int predators = 0;
        int others = 0;
        for (int i = 0; i < 40; i++) {
            List<ItemStack> caught = CatchRoll.rollPredator(tackle);
            if (!caught.isEmpty()) {
                check(helper, caught.get(0).is(CatchRoll.PREDATORS), "a spoon took " + caught.get(0));
                predators++;
            }
            List<ItemStack> plain = CatchRoll.roll(tackle);
            if (!plain.isEmpty() && !plain.get(0).is(CatchRoll.PREDATORS)) {
                others++;
            }
        }
        check(helper, predators >= 30, "predators come for a spoon in a lake: " + predators + " of 40");
        check(helper, others > 0, "the plain roll gives other fish and junk too");
        tackle.discard();
        helper.succeed();
    }

    /**
     * A spoon left alone sinks and lies still, and nothing comes however long it waits; reeled, a predator darts at it and grabs
     * it. The held reel never strikes the fish; a fresh click (the client's strike) hooks it.
     */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void noBiteWhileStill(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = spoonRod(true, FishingItems.IRON_SPOON.get().getDefaultInstance());
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        Vec3 at = helper.absoluteVec(new Vec3(5.5D, 1.95D, 7.5D));
        TackleEntity tackle = TackleEntity.placed(player, rod, at, TackleState.SPOON);
        tackle.onLine().eager();
        tackle.onLine().trusting();
        int[] ticks = {0};
        double[] lowest = {at.y};
        helper.onEachTick(() -> {
            int t = ++ticks[0];
            if (tackle.isRemoved()) {
                helper.fail("the cast ended at tick " + t + " in " + tackle.state());
                return;
            }
            lowest[0] = Math.min(lowest[0], tackle.getY());
            if (t <= 60) {
                check(helper, tackle.state() == TackleState.SPOON && tackle.onLine().liveFish() == null,
                        "nothing comes for a still spoon: " + tackle.state() + " at tick " + t);
                return;
            }
            if (t == 61) {
                check(helper, at.y - lowest[0] > 0.6D, "left alone, the spoon sank: " + (at.y - lowest[0]));
            }
            TackleState state = tackle.state();
            if (state == TackleState.SPOON || state == TackleState.CHASE) {
                if (t % 4 == 1) {
                    // The game's repeat of a held use: the reel turns.
                    tackle.use(player);
                }
                if (t > 140) {
                    helper.fail("no predator came for the reeled spoon: " + state);
                }
                return;
            }
            if (state == TackleState.HIT) {
                if (tackle.hitTicksLeft() > 10) {
                    // Still held: the repeats never strike.
                    tackle.use(player);
                    return;
                }
                check(helper, tackle.onLine().fight() == null, "the held reel struck the fish");
                tackle.strikeSpoon(player);
                return;
            }
            if (state == TackleState.FIGHT) {
                check(helper, tackle.onLine().fight() != null && tackle.caught().is(CatchRoll.PREDATORS),
                        "a fresh click hooked a predator: " + tackle.caught());
                tackle.discard();
                helper.succeed();
                return;
            }
            helper.fail("the spoon went to " + state);
        });
    }

    /**
     * A spoon needs a line on a reel: never on a pole, and a pole with one on its stack casts a plain line. With a spoon on, the
     * float's stats leave the rod's.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void noSpoonOnPole(GameTestHelper helper) {
        ItemStack spoon = FishingItems.IRON_SPOON.get().getDefaultInstance();
        ItemStack pole = Anglers.rod(RodMaterial.WOODEN, false, true);
        ItemStack reeled = Anglers.rod(RodMaterial.WOODEN, true, true);
        ItemStack bare = new ItemStack(FishingItems.ROD.get());
        RodData.setReel(bare, new ItemStack(FishingItems.WOODEN_REEL.get()));
        check(helper, !RodSlots.lure(pole).mayPlace(0, spoon), "a spoon never goes on a pole");
        check(helper, !RodSlots.lure(bare).mayPlace(0, spoon), "a spoon needs a line on the reel");
        check(helper, RodSlots.lure(reeled).mayPlace(0, spoon), "a spoon goes on a reel's line");
        RodSlots.lure(reeled).set(0, spoon.copy());
        check(helper, !RodSlots.tackle(reeled).mayPlace(RodSlots.BOBBER, FishingItems.QUILL_FLOAT.get().getDefaultInstance()),
                "while a spoon is on, no float goes on");
        RodData.setLure(pole, spoon.copy());
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        player.moveTo(helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D)));
        player.setItemInHand(InteractionHand.MAIN_HAND, pole);
        TackleEntity onPole = TackleEntity.placed(player, pole, helper.absoluteVec(new Vec3(1.5D, 2.0D, 3.5D)), TackleState.GROUND);
        check(helper, onPole.pole() && !onPole.spoon() && onPole.floats(), "a pole casts its float, never a spoon");
        onPole.discard();
        // A quill float is sensitive; a spoon on the same rod leaves the float's points out.
        ItemStack quilled = Anglers.rod(RodMaterial.WOODEN, true, false);
        RodTackle.slots(quilled).setStackInSlot(RodSlots.BOBBER, FishingItems.QUILL_FLOAT.get().getDefaultInstance());
        int withFloat = TackleStats.of(quilled).get(Stat.SENSITIVITY);
        RodData.setLure(quilled, spoon.copy());
        int withSpoon = TackleStats.of(quilled).get(Stat.SENSITIVITY);
        check(helper, withFloat == Stat.NEUTRAL + 2 && withSpoon == Stat.NEUTRAL, "the float's points leave with a spoon on: "
                + withFloat + " -> " + withSpoon);
        helper.succeed();
    }

    /** Our rod on a reel with a line, a float, and {@code lure} clipped on (the float stays in its slot, unused). */
    private static ItemStack spoonRod(boolean reel, ItemStack lure) {
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, reel, true);
        RodData.setLure(rod, lure);
        return rod;
    }

    /** A mock angler on {@code x}, looking a little up, who casts {@code rod} with a click. */
    private static Player caster(GameTestHelper helper, double x, ItemStack rod) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        player.moveTo(helper.absoluteVec(new Vec3(x, 2.0D, 1.5D)));
        player.setXRot(-10.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        return player;
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
