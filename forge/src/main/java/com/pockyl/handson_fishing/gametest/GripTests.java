package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.hands.CrankTurn;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.hands.SwingCast;
import com.pockyl.handson_fishing.look.RodLayout;

import static com.pockyl.handson_fishing.gametest.FightTests.check;
import static com.pockyl.handson_fishing.gametest.Poses.key;

/** How a rod lies in a tracked hand (VR): out of the fist, its reel under it, its crank to the free hand; and what is read off it there. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GripTests {
    private static final float ANGLE = 30.0F;
    private static final float SIZE = 0.62F;
    /** Half the width of the arm a VR mod draws, blocks. */
    private static final float ARM = 0.05F;
    /** The iron reel's knob, and the lowest pixel of the handle. */
    private static final Vector3f KNOB = new Vector3f(5.0F, 10.0F, 2.0F);
    private static final float BUTT = -1.0F;

    private GripTests() {
    }

    /** Either hand: the handle runs through the fist, the rod out of its front and up, the reel hangs under, the crank is on the free side. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void rodLiesInEitherHand(GameTestHelper helper) {
        for (boolean left : new boolean[] {false, true}) {
            String hand = left ? "left" : "right";
            Matrix4f grip = RodGrip.matrix(left, ANGLE, SIZE);
            Vector3f held = at(grip, RodGrip.AXIS, RodGrip.GRIP_Y, RodGrip.AXIS);
            check(helper, held.distance(0.0F, -RodGrip.HOLD.y(), RodGrip.HOLD.z()) < 1.0E-5F, "the " + hand + " fist is round the handle, not at " + held);
            Vector3f tip = at(grip, RodLayout.TIP[0], RodLayout.TIP[1], RodLayout.TIP[2]);
            check(helper, tip.z < -0.6F && tip.y > 0.3F && tip.y < 0.5F, "the tip is ahead of the " + hand + " hand and over it, not at " + tip);
            // Where the rod leaves the fist's front it is still inside the arm's outline.
            Vector3f front = new Vector3f(held).lerp(tip, held.z / (held.z - tip.z));
            check(helper, Math.abs(front.y) < ARM && Math.abs(front.x) < ARM, "the rod comes out of the " + hand + " fist, not beside it: " + front);
            Vector3f reel = at(grip, RodGrip.AXIS, RodGrip.AXLE_Y, RodGrip.AXLE_Z);
            Vector3f over = at(grip, RodGrip.AXIS, RodGrip.AXLE_Y, RodGrip.AXIS);
            check(helper, reel.y < over.y - 0.1F, "the reel hangs under the rod in the " + hand + " hand");
            Vector3f knob = at(grip, KNOB.x, KNOB.y, KNOB.z);
            check(helper, left ? knob.x > 0.1F : knob.x < -0.1F, "the crank is on the free hand's side of the " + hand + " hand: " + knob);
            check(helper, grip.determinant() < 0.0F == left, "only a rod in the left hand is mirrored");
            Vector3f aside = at(RodGrip.matrix(left, ANGLE, SIZE, new Vector3f(0.02F, 0.0F, 0.0F)), RodGrip.AXIS, RodGrip.GRIP_Y, RodGrip.AXIS);
            check(helper, aside.distance(left ? 0.02F : -0.02F, 0.0F, 0.0F) < 1.0E-5F, "aside is to the free hand of the " + hand + " hand: " + aside);
            Quaternionf turned = new Quaternionf().rotationYXZ(0.8F, -0.5F, 0.3F);
            Vector3f butt = at(grip, RodGrip.AXIS, BUTT, RodGrip.AXIS);
            Vector3f top = at(grip, RodGrip.AXIS, 20.0F, RodGrip.AXIS);
            Vec3 along = new Vec3(turned.transform(new Vector3f(top).sub(butt).normalize()));
            check(helper, along.distanceTo(RodGrip.way(turned, ANGLE)) < 1.0E-4D, "the rod's way is the matrix's in the " + hand + " hand");
        }
        helper.succeed();
    }

    /** The knob stands at the hand's angle: at its rest nothing is turned, a quarter of the hand's way is a quarter of the crank's. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void crankStandsAtTheHand(GameTestHelper helper) {
        for (Vector3f knob : new Vector3f[] {KNOB, new Vector3f(5.0F, 12.0F, 4.0F), new Vector3f(4.5F, 10.0F, 1.5F)}) {
            double rest = Math.atan2(knob.z - RodGrip.AXLE_Z, knob.y - RodGrip.AXLE_Y);
            check(helper, Math.abs(RodGrip.crankDegrees(rest, knob)) < 1.0E-3D, "an unturned crank has its knob at " + knob);
            check(helper, Math.abs(RodGrip.crankDegrees(rest + Math.PI / 2.0D, knob) - 90.0D) < 1.0E-3D, "a quarter turn of the hand is one");
        }
        helper.succeed();
    }

    /** A pole pulls by being raised: not level, not a little up, in full from half way up and beyond. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void raisedPolePulls(GameTestHelper helper) {
        double[][] pulls = {{-90.0D, 0.0D}, {-20.0D, 0.0D}, {0.0D, 0.0D}, {25.0D, 0.0D}, {40.0D, 0.5D}, {55.0D, 1.0D}, {90.0D, 1.0D}};
        for (double[] pull : pulls) {
            double raised = pull[0] * Mth.DEG_TO_RAD;
            float share = RodGrip.polePull(new Vec3(0.3D * Math.cos(raised), 0.3D * Math.sin(raised), 0.0D));
            check(helper, Math.abs(share - pull[1]) < 0.01D, "a pole at " + pull[0] + " degrees pulls " + share);
        }
        check(helper, RodGrip.polePull(Vec3.ZERO) == 0.0F, "no pole pulls nothing");
        helper.succeed();
    }

    /** The config's ease: a swing too slow to cast casts, a slow turn of the crank is worth twice as much. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void easeCountsMore(GameTestHelper helper) {
        check(helper, slowSwing(1.0D) == null, "a slow swing casts nothing");
        SwingCast.Cast eased = slowSwing(2.0D);
        check(helper, eased != null && Math.abs(eased.yaw()) < 8.0F, "made easier it casts ahead: " + eased);
        float calm = slowTurn(1.0D);
        float easy = slowTurn(2.0D);
        check(helper, calm > 0.2F && Math.abs(easy - 2.0F * calm) < 0.05F, "a slow crank worth " + calm + " is worth " + easy + " made easier");
        helper.succeed();
    }

    private static SwingCast.Cast slowSwing(double ease) {
        SwingCast swing = new SwingCast();
        swing.ease(ease);
        SwingCast.Cast told = null;
        double opens = 1.35D;
        for (Poses.Pose pose : Poses.play(0.0D, 1, key(0.0D, 0.25D, 1.1D, 0.4D, 30.0D, 0.0D), key(0.6D, 0.25D, 1.5D, 0.0D, 130.0D, 0.0D),
                key(2.0D, 0.22D, 1.35D, 0.45D, 25.0D, 0.0D))) {
            SwingCast.Cast cast = swing.tick(pose.palm(), pose.rod(), pose.head(), pose.look(), pose.time() < opens, Poses.TICK);
            told = cast != null ? cast : told;
        }
        return told;
    }

    private static float slowTurn(double ease) {
        CrankTurn crank = new CrankTurn();
        crank.ease(ease);
        for (int i = 0; i < 80; i++) {
            double at = 0.35D * Mth.TWO_PI * i * Poses.TICK;
            crank.tick(new Vec3(0.02D, 0.07D * Math.cos(at), 0.07D * Math.sin(at)), Poses.TICK);
        }
        return crank.share();
    }

    private static Vector3f at(Matrix4f grip, float x, float y, float z) {
        return grip.transformPosition(new Vector3f(x, y, z));
    }
}
