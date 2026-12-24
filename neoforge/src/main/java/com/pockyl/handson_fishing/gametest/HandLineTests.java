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
import com.pockyl.handson_fishing.rod.CastGuard;
import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.HandRules;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The line of a rod in a tracked hand: no button works it, a pole's is as long as it is and its rig goes where the tip takes it, a
 * reel's is as long as the crank leaves it.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HandLineTests {
    /** The tip straight up at the end of a raised arm, and drawn back to the angler, less their eyes. */
    private static final Vec3 UP = new Vec3(0.0D, 1.3D, 0.5D);
    private static final Vec3 BACK = new Vec3(0.0D, 0.0D, 0.3D);

    private HandLineTests() {
    }

    /** What the test does each tick, {@code tick} counted from 1; true when it is done. */
    private interface Each {
        boolean tick(int tick);
    }

    private static void each(GameTestHelper helper, Anglers.Out angler, Each each) {
        // A raised rod's tip is over the structure's roof of barriers.
        Anglers.open(helper);
        int[] tick = {0};
        boolean[] done = {false};
        helper.onEachTick(() -> done[0] = done[0] || each.tick(++tick[0]));
        helper.succeedWhen(() -> {
            helper.assertTrue(done[0], "not done: " + angler.tackle().state());
            angler.leave(helper);
        });
    }

    private static void hold(Anglers.Out angler, Vec3 tip) {
        HandRules.work(angler.player(), 0.0F, 0.0F, false, tip);
    }

    private static Vec3 tip(Anglers.Out angler, Vec3 tip) {
        return angler.player().getEyePosition().add(tip);
    }

    // ---- No button ----

    /** Pressed and held through a wait, neither rod's line comes in; a second after the last word of the hands the button works again. */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void noButtonBringsInALine(GameTestHelper helper) {
        buttons(helper, true);
    }

    @GameTest(template = "pool", timeoutTicks = 120)
    public static void noButtonBringsInAPolesLine(GameTestHelper helper) {
        buttons(helper, false);
    }

    private static void buttons(GameTestHelper helper, boolean reel) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, reel, false);
        TackleEntity tackle = angler.tackle();
        Vec3 from = tackle.position();
        each(helper, angler, tick -> {
            if (tick <= 40) {
                hold(angler, Anglers.TIP);
                angler.use();
                check(helper, !tackle.isRemoved() && tackle.state() == TackleState.WAIT && tackle.reelShare() == 0.0F,
                        "a button in tracked hands, tick " + tick + ": " + tackle.state() + ", " + tackle.reelShare());
            }
            if (tick == 41) {
                double moved = tackle.position().subtract(from).horizontalDistance();
                check(helper, moved < 0.4D, "the float went " + moved);
            }
            if (tick >= 65 && !tackle.isRemoved()) {
                angler.use();
            }
            return tick >= 65 && (tackle.isRemoved() || tackle.reelShare() > 0.0F);
        });
    }

    /** With something at the bait, in the fight and with a tackle on land the button does nothing either. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void noButtonStrikesOrFights(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false);
        TackleEntity tackle = angler.tackle();
        each(helper, angler, tick -> {
            hold(angler, Anglers.TIP);
            if (tick == 3) {
                for (TackleState state : List.of(TackleState.TAKE, TackleState.HIT, TackleState.GROUND)) {
                    tackle.to(state);
                    angler.use();
                    tackle.strikeSpoon(angler.player());
                    check(helper, tackle.state() == state && !tackle.isRemoved(), "a button in " + state + ": " + tackle.state());
                }
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
            }
            if (tick > 3) {
                angler.use();
                check(helper, tackle.state() != TackleState.FIGHT || tackle.reelShare() == 0.0F, "it reels in the fight: " + tackle.reelShare());
            }
            return tick == 20;
        });
    }

    // ---- The pole ----

    /** Raised, a pole lifts its rig out of the water: it hangs on the line, comes to the angler, and is in. The next cast is free. */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void raisedPoleTakesTheRigOut(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, false, false);
        TackleEntity tackle = angler.tackle();
        boolean[] hung = {false};
        each(helper, angler, tick -> {
            // The arm goes up within half a second.
            hold(angler, Anglers.TIP.lerp(UP, Math.min(1.0D, Math.max(0, tick - 10) / 10.0D)));
            if (tick <= 10) {
                check(helper, tackle.state() == TackleState.WAIT, "held out, the float lies: " + tackle.state());
            }
            hung[0] |= tackle.state() == TackleState.GROUND && tackle.getY() > helper.absoluteVec(new Vec3(0.0D, 1.95D, 0.0D)).y;
            if (tackle.isRemoved()) {
                check(helper, hung[0] && tick < 70, "it hung out of the water before: " + hung[0] + ", tick " + tick);
                check(helper, !CastGuard.held(angler.player()), "the next cast is free");
                return true;
            }
            return false;
        });
    }

    /** Lifted a little and lowered again, the rig goes back into the water and fishes on. */
    @GameTest(template = "pool", timeoutTicks = 160)
    public static void loweredPoleFishesOn(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, false, false);
        TackleEntity tackle = angler.tackle();
        // Far out over the water, so that the rig does not come to hand.
        Vec3 high = new Vec3(0.0D, 1.0D, 2.4D);
        Vec3 low = new Vec3(0.0D, -0.2D, 2.4D);
        boolean[] out = {false};
        each(helper, angler, tick -> {
            hold(angler, tick < 5 || tick > 40 ? low : high);
            check(helper, !tackle.isRemoved(), "still out, tick " + tick);
            out[0] |= tick > 5 && tick <= 40 && tackle.state() == TackleState.GROUND;
            if (tick == 40) {
                check(helper, out[0] && tackle.state() == TackleState.GROUND, "up, it hangs: " + tackle.state());
                double hangs = tackle.position().distanceTo(tip(angler, high));
                check(helper, hangs < Cast.HAND_POLE_LINE + 0.3D && tackle.getY() < tip(angler, high).y - 1.5D, "on its line: " + hangs);
            }
            return tick > 50 && tackle.state() == TackleState.WAIT;
        });
    }

    /** Drawn aside and back over the water the pole drags its float along, never further off than the line is long. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void movedPoleDragsTheFloat(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, false, false);
        TackleEntity tackle = angler.tackle();
        Vec3 from = tackle.position();
        each(helper, angler, tick -> {
            Vec3 at = Anglers.TIP.add(-Math.min(1.8D, tick * 0.06D), 0.0D, 0.6D);
            hold(angler, at);
            if (tick > 3) {
                double line = tackle.position().distanceTo(tip(angler, at));
                check(helper, line <= Cast.HAND_POLE_LINE + 0.25D, "the line does not stretch, tick " + tick + ": " + line);
                check(helper, tackle.state() == TackleState.WAIT, "it stays in the water: " + tackle.state());
            }
            if (tick < 40) {
                return false;
            }
            check(helper, tackle.position().subtract(from).horizontalDistance() > 0.2D, "dragged along");
            return true;
        });
    }

    /** A fish on a pole is pulled as far as the tip has gone up past what the line gives; the button and the crank pull nothing. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void poleFightsByItsTip(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, false, false);
        TackleEntity tackle = angler.tackle();
        each(helper, angler, tick -> {
            if (tick == 1) {
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
            }
            Vec3 fish = tackle.onLine().catchAt();
            // Right over the fish, first low, then high.
            Vec3 over = fish.subtract(angler.player().getEyePosition()).multiply(0.6D, 0.0D, 0.6D);
            HandRules.work(angler.player(), 0.0F, 1.0F, false, over.add(0.0D, tick < 10 ? -0.6D : 1.6D, 0.0D));
            if (tackle.state() != TackleState.FIGHT) {
                return tick > 10;
            }
            angler.use();
            if (tick < 10) {
                check(helper, tackle.reelShare() == 0.0F, "low, the line is slack: " + tackle.reelShare());
            } else if (tick == 10) {
                check(helper, tackle.reelShare() > 0.5F, "raised, it pulls: " + tackle.reelShare());
            }
            return tick == 30;
        });
    }

    /**
     * A whole fight with a pole: raised while the line bears it, lowered toward the fish as it goes red (with the tip left at the
     * eyes' height a fish that runs keeps the line at its top, and the hook tears out), the fish tires and comes out on the raised pole.
     */
    @GameTest(template = "pool", timeoutTicks = 1600)
    public static void raisedPoleLandsTheFish(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, false, true);
        TackleEntity tackle = angler.tackle();
        boolean[] lifted = {false};
        boolean[] eases = {false};
        double[] up = {0.0D};
        float[] heading = {0.0F};
        each(helper, angler, tick -> {
            if (tick == 1) {
                // Held before the bite, as any rod in a hand.
                HandRules.work(angler.player(), 0.0F, 0.0F, false, lowered(angler));
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
            }
            if (tackle.state() == TackleState.FIGHT) {
                eases[0] = tackle.onLine().fight().locked() || tackle.tension() > (eases[0] ? 0.3F : 0.75F);
                up[0] = Math.max(0.0D, Math.min(1.0D, up[0] + (eases[0] ? -0.1D : 0.1D)));
                // Against a run aside the rod is swung over, as with a reel.
                heading[0] -= 4.0F * Math.signum(tackle.onLine().fight().side());
                HandRules.work(angler.player(), heading[0], 0.0F, false, lowered(angler).lerp(new Vec3(0.0D, 0.7D, 0.4D), up[0]));
            }
            lifted[0] |= tackle.state() == TackleState.LIFT;
            check(helper, lifted[0] || !tackle.isRemoved() && (tick < 2 || tackle.state() == TackleState.FIGHT), "lost it, tick " + tick
                    + ": " + tackle.state());
            return lifted[0];
        });
    }

    /** The tip of a rod pointed low at the fish, less the angler's eyes. */
    private static Vec3 lowered(Anglers.Out angler) {
        Vec3 over = angler.tackle().onLine().catchAt().subtract(angler.player().getEyePosition()).multiply(1.0D, 0.0D, 1.0D);
        return over.normalize().scale(2.0D).add(0.0D, -0.6D, 0.0D);
    }

    // ---- The strike and what follows ----

    /** A rod lifted a moment before the fish bites strikes as it does; lifted long before, or with nothing there, it does not. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void strikeAMomentEarlyCounts(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false);
        TackleEntity tackle = angler.tackle();
        each(helper, angler, tick -> {
            hold(angler, Anglers.TIP);
            if (tick == 3 || tick == 25) {
                check(helper, !HandRules.lift(angler.player()) && tackle.state() == TackleState.WAIT, "nothing at the hook yet");
            }
            if (tick == 15 || tick == 30) {
                tackle.onLine().arrive();
            }
            if (tick == 17) {
                check(helper, tackle.state() == TackleState.NIBBLE, "a lift long before is forgotten: " + tackle.state());
                tackle.to(TackleState.WAIT);
            }
            if (tick < 32) {
                return false;
            }
            check(helper, tackle.state() == TackleState.FIGHT, "0.25 s early it hooks the fish: " + tackle.state());
            return true;
        });
    }

    /** Hooked by hands, a fish stays on while they do nothing, the rod raised by the strike and lowered again: they come to the reel first. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void hookedFishWaitsForTheHands(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        TackleEntity tackle = angler.tackle();
        each(helper, angler, tick -> {
            // Up by the strike within a quarter of a second, held, then down: the line lies slack.
            Vec3 at = tick < 25 ? Anglers.TIP.lerp(UP, Math.min(1.0D, tick / 5.0D)) : UP.lerp(Anglers.TIP, Math.min(1.0D, (tick - 25) / 8.0D));
            hold(angler, at);
            if (tick == 1) {
                tackle.onLine().hook(List.of(new ItemStack(Items.SALMON)), angler.rod());
            }
            check(helper, tackle.state() == TackleState.FIGHT, "still on, tick " + tick + ": " + tackle.state());
            check(helper, tackle.onLine().fight().slackTicks() == 0 && tackle.onLine().fight().tear() == 0.0F, "nothing counts against them yet, tick " + tick);
            return tick == 99;
        });
    }

    // ---- The reel ----

    /** The rod drawn back draws the float with it; lowered again it leaves slack, which the crank takes up before it draws anything. */
    @GameTest(template = "pool", timeoutTicks = 80)
    public static void reelsLineIsAsLongAsTheCrankLeavesIt(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        TackleEntity tackle = angler.tackle();
        double[] z = new double[4];
        each(helper, angler, tick -> {
            boolean cranks = tick > 40;
            Vec3 at = tick < 5 || tick >= 25 ? Anglers.TIP : Anglers.TIP.lerp(BACK, Math.min(1.0D, (tick - 5) / 10.0D));
            HandRules.work(angler.player(), 0.0F, cranks ? 1.0F : 0.0F, false, at);
            check(helper, cranks || tackle.state() == TackleState.WAIT, "it stays out: " + tackle.state());
            if (tick == 5) {
                z[0] = tackle.getZ();
            } else if (tick == 25) {
                z[1] = tackle.getZ();
                check(helper, z[0] - z[1] > 0.4D, "drawn back, the rod draws the float: " + (z[0] - z[1]));
            } else if (tick == 40) {
                z[2] = tackle.getZ();
                check(helper, Math.abs(z[2] - z[1]) < 0.2D, "lowered, the line lies slack: " + (z[2] - z[1]));
            } else if (tick == 42) {
                check(helper, Math.abs(tackle.getZ() - z[2]) < 0.15D, "the crank takes up the slack first: " + (z[2] - tackle.getZ()));
            } else if (tick == 55) {
                check(helper, z[2] - tackle.getZ() > 0.8D, "then it draws: " + (z[2] - tackle.getZ()));
                return true;
            }
            return false;
        });
    }

    /** A tip no arm can have is none: the line is then taken from the angler, as with a mouse, and nothing flies about. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void nonsenseTipPullsNothing(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        TackleEntity tackle = angler.tackle();
        Player player = angler.player();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        Vec3 from = tackle.position();
        each(helper, angler, tick -> {
            hold(angler, List.of(new Vec3(0.0D, -1000.0D, 0.0D), new Vec3(Double.NaN, 0.0D, 0.0D), new Vec3(0.0D, 40.0D, 0.0D)).get(tick % 3));
            check(helper, tackle.state() == TackleState.WAIT && tackle.position().distanceTo(from) < 0.6D, "it lies where it lay");
            return tick == 30;
        });
    }
}
