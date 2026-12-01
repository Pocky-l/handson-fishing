package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.CastFlight;
import com.pockyl.handson_fishing.tackle.Spot;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.pockyl.handson_fishing.tackle.WaterSurface;

/**
 * How a rod casts, as the server has it: the float stays on the rod while it swings back, a pole's line keeps it within its
 * length of the tip, a reel's cast goes further, a held cast further still; on the water it comes to lie still at the surface,
 * and an empty line is reeled in only while use is held. A reel's line out to its end checks the cast, which drops there and never
 * comes back; fish bite sooner and bigger far out over deep water than by the angler's feet.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CastTests {
    private static final int SWUNG = 40;

    private CastTests() {
    }

    /**
     * Without a reel the float leaves after the swing back and never gets further from the tip than the line; with nothing in
     * reach of the line it hangs from it, still out, until taken back.
     */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void poleLineHolds(GameTestHelper helper) {
        Player player = angler(helper, false, 1.5D, false);
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null) {
            helper.fail("The pole cast nothing");
            return;
        }
        check(helper, player.fishing == null, "our tackle is never vanilla's hook");
        check(helper, tackle.pole() && tackle.winding() && tackle.baseWindUp() == Cast.POLE_WIND_UP,
                "a pole's float waits on the rod while it swings back");
        helper.runAfterDelay(2, () -> check(helper, tackle.winding() && tackle.position().distanceTo(player.getEyePosition()) < 0.6D,
                "during the swing back the float is at the angler: " + tackle.position().distanceTo(player.getEyePosition())));
        double[] furthest = {0.0D, 0.0D};
        helper.onEachTick(() -> {
            furthest[0] = Math.max(furthest[0], tackle.position().subtract(player.position()).horizontalDistance());
            furthest[1] = Math.max(furthest[1], tackle.position().distanceTo(Cast.poleTip(player)));
        });
        helper.runAfterDelay(SWUNG, () -> {
            check(helper, !tackle.winding() && furthest[0] > 1.5D, "the swing sent the float out: " + furthest[0]);
            check(helper, furthest[1] <= Cast.POLE_LINE + 0.05D, "a pole's float stays on its line: " + furthest[1]);
        });
        helper.runAfterDelay(SWUNG + 80, () -> {
            check(helper, !tackle.isRemoved() && tackle.state() == TackleState.GROUND, "it hangs on its line, still out: "
                    + tackle.state() + (tackle.isRemoved() ? " (gone)" : ""));
            check(helper, furthest[1] <= Cast.POLE_LINE + 0.05D, "and stays on it: " + furthest[1]);
            tackle.discard();
            helper.succeed();
        });
    }

    /** With a reel the cast is overhead and goes further than any pole can reach. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void reelCastsFurther(GameTestHelper helper) {
        Player player = angler(helper, true, 1.5D, false);
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null) {
            helper.fail("The rod cast nothing");
            return;
        }
        check(helper, !tackle.pole() && tackle.winding() && tackle.baseWindUp() == Cast.REEL_WIND_UP,
                "a reel's float waits on the rod for the overhead swing");
        double[] furthest = {0.0D};
        helper.onEachTick(() -> furthest[0] = Math.max(furthest[0], tackle.position().subtract(player.position()).horizontalDistance()));
        helper.runAfterDelay(SWUNG, () -> {
            double pole = Cast.POLE_LINE + Cast.ROD_REACH;
            check(helper, !tackle.winding() && furthest[0] > pole + 1.0D,
                    "a reel casts past a pole's reach: " + furthest[0] + " against " + pole);
            tackle.discard();
            helper.succeed();
        });
    }

    /**
     * Use held through the swing back keeps the float on the rod, drawn back, and once let go the cast flies further than a
     * click's.
     */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void heldCastGoesFurther(GameTestHelper helper) {
        Player clicked = angler(helper, true, 1.5D, false);
        Player held = angler(helper, true, 4.5D, true);
        TackleEntity quick = AnglerLink.of(clicked);
        TackleEntity charged = AnglerLink.of(held);
        if (quick == null || charged == null) {
            helper.fail("A rod cast nothing");
            return;
        }
        int release = Cast.REEL_WIND_UP + Cast.CHARGE_FULL;
        helper.runAfterDelay(Cast.REEL_WIND_UP + 4, () -> check(helper, charged.winding() && !quick.winding(),
                "held, the float stays on the rod past the swing back"));
        helper.runAfterDelay(release, held::stopUsingItem);
        // The speed each float leaves with; each is taken back as soon as it has left, before it can land in another test.
        double[] speed = {0.0D, 0.0D};
        helper.onEachTick(() -> {
            if (!quick.winding() && !quick.isRemoved()) {
                speed[0] = leftWith(quick);
                quick.discard();
            }
            if (!charged.winding() && !charged.isRemoved()) {
                speed[1] = leftWith(charged);
                check(helper, charged.charge() >= Cast.CHARGE_FULL, "let go, it casts fully charged: " + charged.charge());
                charged.discard();
            }
        });
        helper.runAfterDelay(release + 6, () -> {
            check(helper, speed[0] > 0.0D && speed[1] > speed[0] * 1.25D, "the held cast leaves faster: " + speed[1] + " against "
                    + speed[0]);
            helper.succeed();
        });
    }

    /**
     * A pole cast into the pool comes down on the water, bobs and lies still: at the surface less a pixel, its place the same
     * from tick to tick, never above or under.
     */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void castLiesStill(GameTestHelper helper) {
        Anglers.pour(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, false, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null) {
            helper.fail("The pole cast nothing");
            return;
        }
        Vec3[] last = {null};
        int[] still = {0};
        helper.onEachTick(() -> {
            if (tackle.isRemoved()) {
                helper.fail("The cast ended by itself in " + tackle.state());
                return;
            }
            if (tackle.state() != TackleState.WAIT) {
                return;
            }
            double rest = WaterSurface.at(helper.getLevel(), tackle.position().add(0.0D, 0.2D, 0.0D)) - TackleEntity.SIT;
            check(helper, Math.abs(tackle.getY() - rest) < 1.0E-3D, "the float lies at the surface: " + tackle.getY() + " against " + rest);
            if (last[0] != null) {
                check(helper, tackle.position().distanceTo(last[0]) < 1.0E-6D, "the float lies still: moved "
                        + tackle.position().distanceTo(last[0]));
            }
            last[0] = tackle.position();
            if (++still[0] >= 20) {
                tackle.discard();
                helper.succeed();
            }
        });
    }

    /**
     * A float lying near the pool's rim and the angler drifts slowly out once it has lain still a while: away from the rim and the
     * bank, never faster than a breeze.
     */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void floatDriftsFromBank(GameTestHelper helper) {
        Anglers.pour(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        TackleEntity tackle = TackleEntity.placed(player, rod, helper.absoluteVec(new Vec3(2.5D, 1.85D, 3.5D)), TackleState.WAIT);
        Vec3[] start = {null};
        Vec3[] last = {null};
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tackle.state() != TackleState.WAIT) {
                helper.fail("Left the wait in " + tick[0] + " ticks: " + tackle.state());
                return;
            }
            Vec3 at = tackle.position();
            if (last[0] != null) {
                double step = at.subtract(last[0]).horizontalDistance();
                check(helper, step < 0.0065D, "a breeze, never faster: " + step + " a tick");
            }
            last[0] = at;
            if (tick[0] == 20) {
                start[0] = at;
            } else if (tick[0] == 35) {
                check(helper, at.distanceTo(start[0]) < 1.0E-6D, "it lies still at first");
            } else if (tick[0] == 95) {
                Vec3 gone = at.subtract(start[0]);
                check(helper, gone.x > 0.05D && gone.z > 0.02D, "it drifts away from the rim and the bank: " + gone);
                tackle.discard();
                helper.succeed();
            }
        });
    }

    /**
     * An empty line comes in only while use is held: the float moves toward the angler, stops when let go, and leaves the water
     * at the bank with nothing on.
     */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void reelsInEmptyLine(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        TackleEntity tackle = angler.tackle();
        int[] tick = {0};
        double[] from = {0.0D};
        Vec3[] stopped = {Vec3.ZERO};
        helper.onEachTick(() -> {
            tick[0]++;
            double distance = tackle.position().subtract(angler.player().position()).horizontalDistance();
            if (tick[0] == 5) {
                from[0] = distance;
                check(helper, angler.useTaken(), "a click on an empty line is taken, not a retrieve");
            } else if (tick[0] > 5 && tick[0] <= 15) {
                angler.reel();
            } else if (tick[0] == 23) {
                check(helper, !tackle.isRemoved() && distance < from[0] - 0.8D, "held, the float comes in: " + from[0] + " -> " + distance);
                check(helper, tackle.state() == TackleState.WAIT, "let go, it lies on the water again: " + tackle.state());
                stopped[0] = tackle.position();
            } else if (tick[0] == 35) {
                check(helper, tackle.position().distanceTo(stopped[0]) < 0.05D, "let go, it stays where it is");
            } else if (tick[0] > 35 && !tackle.isRemoved()) {
                angler.reel();
            } else if (tick[0] > 35) {
                check(helper, !AnglerLink.fishing(angler.player()), "the float left the water at the bank");
                check(helper, FightTests.items(helper, angler.player()).isEmpty(), "with nothing on");
                angler.leave(helper);
                helper.succeed();
            }
        });
    }

    /**
     * The line stays out while the rod it was cast from is in hand, in either hand; another rod taken in hand (its own line is not
     * the one out) takes it in.
     */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void otherRodTakesLineIn(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        ItemStack cast = angler.rod();
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 3) {
                // The same rod moved to the other hand.
                angler.player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                angler.player().setItemInHand(InteractionHand.OFF_HAND, cast);
            } else if (tick[0] == 6) {
                check(helper, !angler.tackle().isRemoved(), "the rod it was cast from, in the other hand, keeps the line out");
                angler.player().setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                angler.player().setItemInHand(InteractionHand.MAIN_HAND, Anglers.rod(RodMaterial.IRON, false, true));
            } else if (tick[0] == 9) {
                check(helper, angler.tackle().isRemoved() && !AnglerLink.fishing(angler.player()), "another rod takes the line in");
                helper.succeed();
            }
        });
    }

    /** How fast a float left the rod, blocks a tick level. */
    private static double leftWith(TackleEntity tackle) {
        CastFlight flight = tackle.flight();
        return flight == null ? 0.0D : flight.launch().velocity().horizontalDistance();
    }

    /** A player up in the air with a rigged rod, looking level, who has just cast: with a click, or holding use. */
    private static Player angler(GameTestHelper helper, boolean reel, double x, boolean hold) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        player.moveTo(helper.absoluteVec(new Vec3(x, 6.0D, 1.5D)));
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, reel, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        if (!hold) {
            player.stopUsingItem();
        }
        return player;
    }

    /** A cast flung harder than the line is long is checked at its end and drops there: never further, never back toward the rod. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void reelLineRunsOut(GameTestHelper helper) {
        Vec3 start = new Vec3(0.0D, 64.0D, 0.0D);
        CastFlight flight = new CastFlight(new CastFlight.Launch(start, new Vec3(3.0D, 0.6D, 1.0D), null, Cast.REEL_LINE));
        double furthest = 0.0D;
        double before = 0.0D;
        boolean back = false;
        for (int tick = 0; tick < 120; tick++) {
            flight.step();
            double out = flight.position().subtract(start).horizontalDistance();
            back |= out < before - 1.0E-6D;
            before = out;
            furthest = Math.max(furthest, out);
        }
        check(helper, flight.runOut(), "the line ran out");
        check(helper, furthest <= Cast.REEL_LINE + 1.0E-6D, "never past the line's end: " + furthest);
        check(helper, furthest > Cast.REEL_LINE - 0.01D, "checked at the line's end: " + furthest);
        check(helper, !back, "never drawn back toward the rod in the air");
        check(helper, flight.velocity().horizontalDistance() < 1.0E-9D && flight.velocity().y < 0.0D, "it drops straight down");
        CastFlight.Launch read = CastFlight.Launch.read(flight.launch().write());
        check(helper, read != null && read.line() == Cast.REEL_LINE && read.tether() == null, "a reel's line end is synced");
        helper.succeed();
    }

    /** By the feet over shallows the wait runs at half speed and only the smaller fish come; far out over deep water, the reverse. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void farWaterBitesSooner(GameTestHelper helper) {
        double near = Spot.of(3.0D, 1.0D);
        double far = Spot.of(16.0D, 5.0D);
        check(helper, near < Spot.POOR, "by the feet is poor water: " + near);
        check(helper, far > 0.99D, "far over deep water is the best: " + far);
        check(helper, Spot.pace(near) <= 0.55D && Spot.pace(far) >= 1.6D, "the wait: " + Spot.pace(near) + " / " + Spot.pace(far));
        check(helper, Spot.top(near) < 0.65D && Spot.top(far) > 0.99D, "the heaviest: " + Spot.top(near) + " / " + Spot.top(far));
        check(helper, Spot.of(10.0D, 3.0D) > near && Spot.of(10.0D, 3.0D) < far, "between is between");
        helper.succeed();
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
