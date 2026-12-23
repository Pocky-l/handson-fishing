package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.hands.CrankTurn;
import com.pockyl.handson_fishing.hands.HandWay;
import com.pockyl.handson_fishing.hands.RodSweep;
import com.pockyl.handson_fishing.hands.SwingCast;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.DoubleFunction;

import static com.pockyl.handson_fishing.gametest.FightTests.check;
import static com.pockyl.handson_fishing.gametest.Poses.key;

/**
 * What a tracked hand's motion is taken for ({@link Poses}: made-up poses with a tracker's noise): every way to swing a rod casts, once,
 * where it was swung and as hard, in full when the finger opens in time and shorter the further off; what is no swing never does; a
 * lift strikes, and nothing slower; a crank turned any way round counts, a hand at rest or passing by does not.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GestureTests {
    /** Never opened, never closed: beyond any series. */
    private static final double NEVER = 99.0D;
    private static final double[] FACINGS = {0.0D, 137.0D, -100.0D};
    private static final int SEEDS = 8;

    /** The rod held ahead at rest, drawn back over the shoulder, and brought forward. */
    private static final Poses.Key REST = key(0.0D, 0.25D, 1.1D, 0.4D, 30.0D, 0.0D);
    private static final Poses.Key BACK = key(0.45D, 0.25D, 1.5D, 0.0D, 130.0D, 0.0D);
    private static final Poses.Key FORWARD = key(0.9D, 0.22D, 1.35D, 0.45D, 25.0D, 0.0D);
    /** The rod laid back to the right, level, and swept to the front. */
    private static final Poses.Key ASIDE = key(0.0D, 0.5D, 1.1D, 0.1D, 10.0D, 100.0D);
    private static final Poses.Key SWEPT = key(0.4D, 0.1D, 1.1D, 0.5D, 15.0D, -15.0D);
    /** Hanging back by the hip, and swung up ahead from there. */
    private static final Poses.Key BELOW = key(0.0D, 0.3D, 0.9D, -0.05D, -70.0D, 0.0D);
    private static final Poses.Key SWUNG_UP = key(0.45D, 0.25D, 1.15D, 0.4D, 25.0D, 0.0D);

    private GestureTests() {
    }

    /** Overhead, sideways from either hand, from below, by the wrist alone from a chair: each casts once, ahead (a sideways one aside). */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void swingsCast(GameTestHelper helper) {
        casts(helper, "an overhead swing", 0.3F, 0.7F, 5.0D, REST, BACK, BACK.at(0.55D), FORWARD);
        casts(helper, "a relaxed overhead swing", 0.2F, 0.5F, 5.0D, REST, BACK, BACK.at(0.55D), FORWARD.at(1.05D));
        casts(helper, "a hard overhead swing", 0.4F, 0.9F, 5.0D, REST, BACK, BACK.at(0.55D), FORWARD.at(0.8D));
        casts(helper, "a throw as hard as an arm can", 0.95F, 1.0F, 8.0D, REST, BACK, BACK.at(0.55D), FORWARD.at(0.66D));
        casts(helper, "a rod kept over the shoulder a while", 0.3F, 0.7F, 5.0D, BACK.at(0.0D), BACK.at(4.0D), FORWARD.at(4.35D));
        casts(helper, "a sideways swing", 0.3F, 0.8F, 80.0D, ASIDE, SWEPT);
        casts(helper, "a left hand's sideways swing", 0.3F, 0.8F, 80.0D, key(0.0D, -0.5D, 1.1D, 0.1D, 10.0D, -100.0D),
                key(0.4D, -0.1D, 1.1D, 0.5D, 15.0D, 15.0D));
        casts(helper, "a swing from below", 0.2F, 0.6F, 8.0D, BELOW, SWUNG_UP);
        casts(helper, "a flick of the wrist from a chair", 0.1F, 0.4F, 8.0D,
                key(0.0D, 0.2D, 0.8D, 0.3D, 80.0D, 0.0D).eyes(Poses.SITTING), key(0.2D, 0.2D, 0.8D, 0.3D, 30.0D, 0.0D).eyes(Poses.SITTING));
        casts(helper, "a swing right after a snap turn", 0.3F, 0.7F, 5.0D, -45.0D, REST.turned(-45.0D, -45.0D),
                REST.turned(0.0D, 0.0D).at(0.001D), BACK.at(0.4D), FORWARD.at(0.75D));
        // Nothing asked for but a hand that moves: no drawing back, no arm's length, no look that way.
        Poses.Key ahead = key(0.0D, 0.25D, 1.1D, 0.4D, 45.0D, 0.0D);
        casts(helper, "a short toss from where the rod is held", 0.03F, 0.3F, 14.0D, ahead, key(0.25D, 0.25D, 1.1D, 0.42D, 20.0D, 0.0D));
        casts(helper, "the hand put out with a level rod", 0.02F, 0.3F, 14.0D, key(0.0D, 0.25D, 1.1D, 0.2D, 10.0D, 0.0D),
                key(0.3D, 0.25D, 1.1D, 0.65D, 10.0D, 0.0D));
        casts(helper, "the rod tossed up", 0.05F, 0.4F, 8.0D, key(0.0D, 0.25D, 1.1D, 0.4D, -20.0D, 0.0D), key(0.25D, 0.25D, 1.2D, 0.4D, 30.0D, 0.0D));
        casts(helper, "a swing past an angler who looks aside", 0.3F, 0.7F, 5.0D, REST.turned(0.0D, 80.0D), BACK.turned(0.0D, 80.0D),
                BACK.turned(0.0D, 80.0D).at(0.55D), FORWARD.turned(0.0D, 80.0D));
        casts(helper, "a swing with the whole body in it", 0.3F, 0.9F, 80.0D, ASIDE.turned(0.0D, 50.0D), SWEPT);
        helper.succeed();
    }

    /**
     * Whenever the finger opens about the swing, the line flies, and nearly as far as in the best moment. Never opened, or opened with the
     * rod at rest again: none.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void releaseIsForgiven(GameTestHelper helper) {
        Poses.Key[] keys = {REST, BACK, BACK.at(0.55D), FORWARD, FORWARD.at(1.9D)};
        for (int seed = 0; seed < SEEDS; seed++) {
            List<Poses.Pose> poses = Poses.play(30.0D, seed, keys);
            check(helper, Poses.casts(poses, -1.0D, NEVER).isEmpty(), "never opened, the line stays on the rod");
            check(helper, Poses.casts(poses, NEVER, NEVER).isEmpty(), "the line not held: no cast");
            check(helper, Poses.casts(poses, -1.0D, 1.35D).isEmpty(), "opened long after the swing: no cast");
            float best = opened(helper, poses, 0.72D);
            for (double at = 0.56D; at < 1.0D; at += 0.04D) {
                float power = opened(helper, poses, at);
                check(helper, power >= 0.7F * best && power <= best + 0.05F, "opened at " + at + ": " + power + ", at best " + best);
            }
            // A press as short as a click in the middle of the swing holds the line too.
            check(helper, Poses.casts(poses, 0.68D, 0.72D).size() == 1, "held for a moment only");
        }
        helper.succeed();
    }

    /** The hand not seen in the middle of the swing (behind the head), or the trigger let go meanwhile: the line flies all the same. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void unseenHandStillCasts(GameTestHelper helper) {
        for (int seed = 0; seed < SEEDS; seed++) {
            SwingCast swing = new SwingCast();
            int casts = 0;
            double last = -1.0D;
            for (Poses.Pose pose : Poses.play(0.0D, seed, REST, BACK, BACK.at(0.55D), FORWARD)) {
                if (pose.time() > 0.4D && pose.time() < 0.52D) {
                    continue;
                }
                casts += swing.tick(pose.palm(), pose.rod(), pose.head(), pose.look(), pose.time() < 0.75D, pose.time() - last) == null ? 0 : 1;
                last = pose.time();
            }
            check(helper, casts == 1, "a gap in the back swing: " + casts);
            swing.reset();
            for (Poses.Pose pose : Poses.play(0.0D, seed, REST, BACK, BACK.at(0.55D), FORWARD)) {
                if (pose.time() < 0.75D) {
                    swing.tick(pose.palm(), pose.rod(), pose.head(), pose.look(), true, Poses.FRAME);
                }
            }
            swing.open();
            check(helper, swing.waits() && swing.unseen() != null && !swing.waits(), "let go while the hand is not seen: " + swing.said());
        }
        helper.succeed();
    }

    /**
     * The line flies where the tip was moving as the finger opened, as hard as the rod went then: many swings of every kind, by either
     * hand, opened a little early or late, with the noise of a tracker.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void castFliesWhereTheTipWent(GameTestHelper helper) {
        Poses.Key flicked = key(0.0D, 0.25D, 1.05D, 0.3D, 80.0D, 0.0D);
        flies(helper, "overhead", 3.0D, 0.72D, REST, BACK, BACK.at(0.55D), FORWARD);
        flies(helper, "overhead, hard", 5.0D, 0.67D, REST, BACK, BACK.at(0.55D), FORWARD.at(0.82D));
        flies(helper, "overhead, slow", 3.0D, 0.8D, REST, BACK, BACK.at(0.55D), FORWARD.at(1.05D));
        flies(helper, "aslant", 6.0D, 0.72D, REST, BACK, key(0.55D, 0.3D, 1.5D, 0.0D, 110.0D, 25.0D), key(0.9D, 0.2D, 1.3D, 0.45D, 20.0D, -10.0D));
        // Right in the middle of its turn the rod has gone round forty degrees and the tip goes across: opened sooner it goes ahead.
        flies(helper, "sideways", 9.0D, 0.14D, ASIDE, SWEPT);
        flies(helper, "sideways by the left hand", 9.0D, 0.14D, key(0.0D, -0.5D, 1.1D, 0.1D, 10.0D, -100.0D), key(0.4D, -0.1D, 1.1D, 0.5D, 15.0D, 15.0D));
        flies(helper, "a flick of the wrist", 8.0D, 0.6D, flicked, flicked.at(0.5D), key(0.7D, 0.25D, 1.05D, 0.33D, 30.0D, 0.0D));
        helper.succeed();
    }

    private static void flies(GameTestHelper helper, String what, double off, double opens, Poses.Key... keys) {
        Random random = new Random(11L);
        for (int i = 0; i < 60; i++) {
            double facing = random.nextDouble() * 360.0D;
            double at = opens + (random.nextDouble() - 0.5D) * 0.06D;
            List<Poses.Told> told = Poses.casts(Poses.play(facing, i, keys), -9.0D, at);
            check(helper, told.size() == 1, what + ", opened at " + at + ", casts once: " + told);
            double[] way = Poses.tipWay(facing, at, keys);
            double turned = Mth.wrapDegrees(told.get(0).cast().yaw() - way[0]);
            check(helper, Math.abs(turned) <= off, what + ", opened at " + at + ", flies " + turned + " degrees off the tip's way");
            double fastest = way[1];
            for (double around = -SwingCast.BEFORE; around <= SwingCast.AFTER; around += 0.01D) {
                fastest = Math.max(fastest, Poses.tipWay(facing, at + around, keys)[1]);
            }
            float want = SwingCast.power(fastest);
            check(helper, told.get(0).cast().power() <= want + 0.04F && told.get(0).cast().power() >= 0.72F * want - 0.04F, what + " casts " + told.get(0).cast().power() + " for " + want);
            check(helper, told.get(0).time() - at < SwingCast.AFTER + 0.03D, "and at once: " + (told.get(0).time() - at));
        }
    }

    private static float opened(GameTestHelper helper, List<Poses.Pose> poses, double at) {
        List<Poses.Told> told = Poses.casts(poses, -1.0D, at);
        check(helper, told.size() == 1 && Math.abs(Mth.wrapDegrees(told.get(0).cast().yaw() - 30.0F)) < 5.0F, "opened at " + at + " one cast ahead: " + told);
        return told.get(0).cast().power();
    }

    /** The line held on to through a swing is there for the next one, drawn back in between, and opening then counts by that one. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void nextSwingCasts(GameTestHelper helper) {
        for (int seed = 0; seed < SEEDS; seed++) {
            List<Poses.Pose> twice = Poses.play(30.0D, seed, REST, BACK, BACK.at(0.55D), FORWARD, BACK.at(1.35D), BACK.at(1.45D), FORWARD.at(1.8D));
            check(helper, opened(helper, twice, 0.72D) > 0.3F && opened(helper, twice, 1.65D) > 0.3F, "opened in either swing it casts");
        }
        helper.succeed();
    }

    /** The same swing by an arm a fifth faster each time casts clearly further each time, from a gentle toss to the hardest. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void harderSwingsFlyFurther(GameTestHelper helper) {
        float before = 0.0F;
        float first = 0.0F;
        for (double seconds = 1.6D; seconds > 0.18D; seconds /= 1.2D) {
            List<Poses.Told> told = Poses.casts(Poses.play(0.0D, 3L, REST, BACK.at(1.5D), BACK.at(1.6D), FORWARD.at(1.6D + seconds)), -9.0D,
                    1.6D + seconds * 0.5D);
            check(helper, told.size() == 1 && told.get(0).cast().power() > before * 1.1F + 0.01F, "a swing of " + seconds + " s: " + told + " after " + before);
            before = told.get(0).cast().power();
            first = first == 0.0F ? before : first;
        }
        check(helper, first < 0.15F && before > 0.75F, "over the whole range: " + first + " to " + before);
        helper.succeed();
    }

    /** A finger opened with the hand as good as still, or while the angler only turns, looks or ducks: nothing flies. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void stillHandCastsNothing(GameTestHelper helper) {
        Poses.Key ahead = key(0.0D, 0.25D, 1.1D, 0.4D, 20.0D, 0.0D);
        castsNothing(helper, "a resting hand", ahead, ahead.at(2.0D));
        castsNothing(helper, "the rod moved slowly", ahead, key(2.8D, 0.3D, 1.2D, 0.45D, 50.0D, 10.0D));
        castsNothing(helper, "turning round with the rod", round(ahead, 1.0D, 0.0D));
        castsNothing(helper, "a turn of the stick", ahead, ahead.turned(360.0D, 360.0D).at(1.2D));
        castsNothing(helper, "a snap turn", ahead, ahead.turned(45.0D, 45.0D).at(0.0001D), ahead.turned(45.0D, 45.0D).at(1.0D));
        castsNothing(helper, "a glance aside", ahead, ahead.turned(0.0D, 80.0D).at(0.2D), ahead.turned(0.0D, 80.0D).at(1.0D));
        castsNothing(helper, "ducking", ahead, ahead.eyes(1.1D).at(0.35D));
        castsNothing(helper, "trembling", trembling(ahead));
        // Straight back: no line flies behind.
        castsNothing(helper, "the hand drawn back", key(0.0D, 0.25D, 1.1D, 0.6D, 10.0D, 0.0D), key(0.35D, 0.25D, 1.1D, 0.1D, 10.0D, 0.0D));
        helper.succeed();
    }

    /** The tracking lost and found again elsewhere is no swing, and numbers that are none do no harm. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void lostTrackingCastsNothing(GameTestHelper helper) {
        SwingCast swing = new SwingCast();
        Vec3 head = new Vec3(0.0D, Poses.STANDING, 0.0D);
        Vec3 look = new Vec3(0.0D, 0.0D, 1.0D);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        for (int i = 0; i < 40; i++) {
            Vec3 palm = i % 10 == 5 ? new Vec3(0.0D, 0.0D, 1.6D) : new Vec3(0.2D, 1.4D, i % 10 == 6 ? 0.1D : 0.0D);
            check(helper, swing.tick(palm, up, head, look, i % 3 != 0, Poses.FRAME) == null, "a palm that jumps about casts nothing");
            check(helper, swing.tick(new Vec3(Double.NaN, 0.0D, 0.0D), up, head, look, i % 3 != 0, Poses.FRAME) == null, "nor does no number");
            check(helper, swing.tick(palm, Vec3.ZERO, head, look, i % 3 != 0, Double.NaN) == null, "nor a rod without a way");
        }
        helper.succeed();
    }

    /** A lift by the wrist or the arm strikes, and so does a clear sweep aside; what an angler does while waiting does not. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void liftStrikes(GameTestHelper helper) {
        Poses.Key ahead = key(0.0D, 0.25D, 1.1D, 0.4D, 20.0D, 0.0D);
        strikes(helper, "a lift of the wrist", 1, ahead, key(0.2D, 0.25D, 1.1D, 0.4D, 45.0D, 0.0D));
        strikes(helper, "a lift of the arm", 1, ahead, key(0.3D, 0.25D, 1.4D, 0.35D, 50.0D, 0.0D));
        strikes(helper, "a sweep aside", 1, ahead, key(0.3D, 0.5D, 1.1D, 0.2D, 25.0D, 85.0D));
        strikes(helper, "two lifts, the rod lowered between", 2, ahead, key(0.25D, 0.25D, 1.2D, 0.4D, 50.0D, 0.0D),
                key(0.8D, 0.25D, 1.2D, 0.4D, 50.0D, 0.0D), ahead.at(1.6D), ahead.at(2.4D), key(2.65D, 0.25D, 1.2D, 0.4D, 50.0D, 0.0D));
        strikes(helper, "the rod raised slowly", 0, ahead, key(1.3D, 0.25D, 1.25D, 0.4D, 60.0D, 0.0D));
        strikes(helper, "the rod lowered", 0, key(0.0D, 0.25D, 1.3D, 0.3D, 80.0D, 0.0D), key(0.5D, 0.25D, 1.1D, 0.4D, 10.0D, 0.0D));
        strikes(helper, "the rod laid over against a run", 0, ahead, key(1.0D, 0.5D, 1.1D, 0.2D, 25.0D, 85.0D));
        strikes(helper, "trembling", 0, trembling(ahead));
        Poses.Key[] breath = new Poses.Key[6];
        for (int i = 0; i < 6; i++) {
            breath[i] = i % 2 == 0 ? ahead.at(i * 2.0D) : key(i * 2.0D, 0.25D, 1.12D, 0.4D, 22.0D, 0.0D);
        }
        strikes(helper, "breathing", 0, breath);
        strikes(helper, "ducking under a still hand", 0, ahead, ahead.eyes(1.1D).at(0.35D));
        strikes(helper, "standing up with the rod", 0, key(0.0D, 0.25D, 0.7D, 0.4D, 20.0D, 0.0D).eyes(Poses.SITTING),
                key(0.6D, 0.25D, 1.17D, 0.4D, 20.0D, 0.0D));
        strikes(helper, "a snap turn", 0, ahead, ahead.turned(45.0D, 45.0D).at(0.0001D), ahead.turned(45.0D, 45.0D).at(1.0D));
        strikes(helper, "turning round with the rod", 0, round(ahead, 1.0D, 0.15D));
        helper.succeed();
    }

    /** No rest is asked for, no pose and no way but ahead and down: a hand that sways, nods along or cranks strikes the moment it jerks. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void anyJerkStrikes(GameTestHelper helper) {
        Poses.Key ahead = key(0.0D, 0.25D, 1.1D, 0.4D, 20.0D, 0.0D);
        Poses.Key[] sways = swaying(ahead, 0.04D, 8.0D, 0.6D, 8);
        strikes(helper, "swaying about", 0, sways);
        strikes(helper, "the rod's hand while the other cranks", 0, swaying(ahead, 0.02D, 5.0D, 0.5D, 12));
        strikes(helper, "walking with the rod", 0, swaying(ahead, 0.03D, 4.0D, 0.27D, 16));
        double end = sways[sways.length - 1].time();
        strikes(helper, "a lift out of the swaying", 1, and(sways, key(end + 0.25D, 0.25D, 1.2D, 0.4D, 50.0D, 0.0D)));
        strikes(helper, "a lift with the rod held high", 1, key(0.0D, 0.25D, 1.3D, 0.35D, 60.0D, 0.0D), key(0.25D, 0.25D, 1.55D, 0.2D, 75.0D, 0.0D));
        strikes(helper, "the upright rod jerked back", 1, key(0.0D, 0.25D, 1.2D, 0.45D, 80.0D, 0.0D), key(0.25D, 0.25D, 1.2D, 0.2D, 115.0D, 0.0D));
        strikes(helper, "the level rod drawn back", 1, key(0.0D, 0.25D, 1.1D, 0.55D, 5.0D, 0.0D), key(0.25D, 0.25D, 1.12D, 0.1D, 5.0D, 0.0D));
        strikes(helper, "a jerk aside", 1, ahead, key(0.25D, 0.35D, 1.1D, 0.35D, 20.0D, 45.0D));
        strikes(helper, "the rod put ahead", 0, ahead, key(0.3D, 0.25D, 1.1D, 0.7D, 15.0D, 0.0D));
        helper.succeed();
    }

    /** {@code times} ways to and fro, {@code seconds} each: {@code metres} at the palm, {@code degrees} at the rod. */
    private static Poses.Key[] swaying(Poses.Key pose, double metres, double degrees, double seconds, int times) {
        Poses.Key[] keys = new Poses.Key[times];
        for (int i = 0; i < times; i++) {
            int way = i % 2 == 0 ? 1 : -1;
            keys[i] = new Poses.Key(i * seconds, pose.palm().add(way * metres * 0.5D, way * metres * 0.5D, 0.0D), pose.up() + way * degrees * 0.5D,
                    pose.aside() + way * degrees * 0.5D, 0.0D, 0.0D, pose.eyes());
        }
        return keys;
    }

    private static Poses.Key[] and(Poses.Key[] keys, Poses.Key last) {
        Poses.Key[] all = Arrays.copyOf(keys, keys.length + 1);
        all[keys.length] = last;
        return all;
    }

    /**
     * The free hand still, at the side, at the belly, by the reel or on it: whatever the rod does (a cast, a strike, swaying, trembling,
     * the player walking, turning round) turns no crank, neither for the server nor drawn. Going round while the rod sways it winds in full.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void onlyTheHandTurnsTheCrank(GameTestHelper helper) {
        Poses.Key ahead = key(0.0D, 0.25D, 1.1D, 0.4D, 20.0D, 0.0D);
        Map<String, Poses.Key[]> rods = new LinkedHashMap<>();
        rods.put("a cast", new Poses.Key[] {REST, BACK, BACK.at(0.55D), FORWARD, REST.at(1.6D), BACK.at(2.0D), FORWARD.at(2.4D)});
        rods.put("strikes", new Poses.Key[] {ahead, key(0.2D, 0.25D, 1.3D, 0.35D, 60.0D, 0.0D), ahead.at(0.8D), key(1.0D, 0.25D, 1.3D, 0.35D, 60.0D, 0.0D)});
        rods.put("swaying", swaying(ahead, 0.1D, 25.0D, 0.4D, 24));
        rods.put("trembling", trembling(ahead));
        rods.put("turning round", round(ahead, 1.0D, 0.1D));
        Vec3 reel = ahead.palm().add(0.0D, 0.02D, 0.09D);
        for (Vec3 off : new Vec3[] {Vec3.ZERO, new Vec3(-0.06D, 0.05D, 0.0D), new Vec3(-0.2D, 0.0D, 0.0D), new Vec3(0.0D, -0.3D, 0.0D), new Vec3(-0.5D, 0.0D, 0.0D),
                new Vec3(-0.45D, -0.4D, -0.45D), new Vec3(-0.3D, -0.1D, -0.3D)}) {
            for (var rod : rods.entrySet()) {
                for (boolean holds : new boolean[] {false, true}) {
                    Turned still = byTheRod(rod.getValue(), time -> reel.add(off), holds, rod.getKey().equals("turning round"));
                    check(helper, still.any == 0.0F && still.least == 0.0F, "a still hand " + off + " from the reel, " + rod.getKey() + ", holding " + holds + ": " + still);
                }
            }
        }
        for (String what : List.of("swaying", "trembling")) {
            Turned turns = byTheRod(what.equals("swaying") ? swaying(ahead, 0.04D, 10.0D, 0.5D, 16) : rods.get(what), null, true, false);
            check(helper, turns.average > 0.9F, "cranking, the rod " + what + ": " + turns);
        }
        // The hand has to be at the reel: from the disc the knob goes round on.
        check(helper, CrankTurn.fromCrank(new Vec3(-0.05D, 0.05D, 0.0D), -0.1D, 0.07D) == 0.0D
                && Math.abs(CrankTurn.fromCrank(new Vec3(-0.05D, 0.0D, 0.2D), -0.1D, 0.07D) - 0.13D) < 1.0E-6D
                && Math.abs(CrankTurn.fromCrank(new Vec3(-0.4D, 0.0D, 0.0D), -0.1D, 0.07D) - 0.3D) < 1.0E-6D, "metres from the crank");
        helper.succeed();
    }

    /**
     * What a free hand makes of the crank while the rod goes by {@code keys}: {@code hand} from the feet in the player's own frame, or null
     * for one that turns the crank of the moving rod. {@code least}: 1 when the drawn crank would have gone round. {@code rides}: it turns
     * with the body.
     */
    private static Turned byTheRod(Poses.Key[] keys, DoubleFunction<Vec3> hand, boolean holds, boolean rides) {
        CrankTurn crank = new CrankTurn();
        HandWay way = new HandWay();
        if (!holds) {
            crank.hover();
        }
        Random random = new Random(3L);
        double turned = 0.0D;
        float any = 0.0F;
        float went = 0.0F;
        float sum = 0.0F;
        int counted = 0;
        List<Poses.Pose> poses = Poses.play(Poses.TICK, 0.0D, 3L, keys);
        for (Poses.Pose pose : poses) {
            // As a hand has it, with no twist of its own: turned about the vertical, then lowered from upright.
            Vec3 points = pose.rod();
            Quaternionf rod = new Quaternionf().rotateY((float) Math.atan2(points.x, points.z))
                    .rotateX((float) Math.atan2(points.horizontalDistance(), points.y));
            Vec3 axle = pose.palm().add(pose.rod().scale(0.1D));
            Vec3 noise = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(0.0015D);
            Vec3 palm;
            if (hand == null) {
                palm = axle.add(new Vec3(rod.transform(circle(0.07D, CrankTurn.WINDS * 1.0D, 0.0D, 0.0D).apply(pose.time()).toVector3f())));
            } else {
                double yaw = rides ? Math.atan2(-pose.rod().x, pose.rod().z) * Mth.RAD_TO_DEG : 0.0D;
                palm = Poses.facing(hand.apply(pose.time()), yaw);
            }
            palm = palm.add(noise);
            Vec3 own = way.tick(palm, pose.head(), pose.look());
            Vec3 from = CrankTurn.inRod(palm, axle, rod);
            double step = crank.tick(from, from.subtract(CrankTurn.inRod(palm.subtract(own), axle, rod)), Poses.TICK);
            turned += step;
            any = Math.max(any, crank.share());
            went = Math.max(went, crank.goes() && !crank.hovers() ? 1.0F : 0.0F);
            if (pose.time() > poses.get(0).time() + 1.5D) {
                sum += crank.share();
                counted++;
            }
        }
        return new Turned(turned / Mth.TWO_PI, went, any, sum / Math.max(1, counted), any);
    }

    /** A crank turned small or wide, off its axle or aslant: every turn is counted, and a calm one the way it winds is worth a held use. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void crankCountsTurns(GameTestHelper helper) {
        for (double radius : new double[] {0.025D, 0.06D, 0.25D}) {
            for (int way : new int[] {1, -1}) {
                Turned calm = crank(circle(radius, way, 0.0D, 0.0D), 5.0D);
                check(helper, Math.abs(calm.turns - way * 5.0D) < 0.25D, "five turns " + radius + " m out: " + calm);
                check(helper, way == CrankTurn.WINDS ? calm.least > 0.95F : calm.any == 0.0F, "a turn a second is a held use, back it is nothing: " + calm);
            }
        }
        Turned half = crank(circle(0.06D, CrankTurn.WINDS * 0.5D, 0.0D, 0.0D), 6.0D);
        check(helper, half.least > 0.4F && half.most < 0.72F, "half as fast is worth about half: " + half);
        Turned fast = crank(circle(0.06D, CrankTurn.WINDS * 3.0D, 0.0D, 0.0D), 4.0D);
        check(helper, fast.most == 1.0F && fast.least == 1.0F, "racing is worth no more: " + fast);
        Turned aslant = crank(circle(0.06D, CrankTurn.WINDS * 1.0D, 60.0D, 0.0D), 5.0D);
        check(helper, Math.abs(Math.abs(aslant.turns) - 5.0D) < 0.3D && aslant.average > 0.9F && aslant.least > 0.6F,
                "a circle drawn aslant counts: " + aslant);
        Turned off = crank(circle(0.05D, CrankTurn.WINDS * 1.0D, 0.0D, 0.13D), 6.0D);
        check(helper, Math.abs(off.turns) > 5.0D && off.least > 0.95F, "a circle beside the axle is learnt: " + off);
        helper.succeed();
    }

    /** A hand resting on the knob, trembling, or moved to and fro reels nothing; a reel stands as soon as the hand does. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void restingHandTurnsNothing(GameTestHelper helper) {
        Turned rest = crank(time -> new Vec3(0.02D, 0.06D, 0.0D), 6.0D);
        check(helper, rest.most == 0.0F && Math.abs(rest.turns) < 0.05D, "a resting hand: " + rest);
        Turned trembling = crank(time -> new Vec3(0.02D, 0.06D + 0.003D * Math.sin(50.0D * time), 0.003D * Math.sin(43.0D * time)), 6.0D);
        check(helper, trembling.most == 0.0F && Math.abs(trembling.turns) < 0.15D, "a trembling hand: " + trembling);
        Turned pumped = crank(time -> new Vec3(0.0D, 0.04D * Math.cos(Mth.TWO_PI * time), 0.0D), 6.0D);
        check(helper, pumped.most == 0.0F, "a hand moved to and fro: " + pumped);
        Turned pausing = crank(time -> {
            // A second round, a fifth of one still at the top.
            double turn = Math.floor(time / 1.2D) + Math.min(1.0D, time % 1.2D);
            return new Vec3(0.0D, 0.06D * Math.cos(Mth.TWO_PI * turn), CrankTurn.WINDS * 0.06D * Math.sin(Mth.TWO_PI * turn));
        }, 7.2D);
        check(helper, pausing.least < 0.5F && pausing.most > 0.95F, "a pause at the top of a turn stands the reel, the next turn goes on: " + pausing);
        CrankTurn stops = new CrankTurn();
        for (double time = 0.0D; time < 2.25D; time += Poses.TICK) {
            Vec3 palm = circle(0.06D, CrankTurn.WINDS * 1.0D, 0.0D, 0.0D).apply(Math.min(2.0D, time));
            stops.tick(palm, palm.subtract(circle(0.06D, CrankTurn.WINDS * 1.0D, 0.0D, 0.0D).apply(Math.min(2.0D, time - Poses.TICK))), Poses.TICK);
        }
        check(helper, stops.share() == 0.0F, "a quarter of a second after the hand stops the reel stands: " + stops.share());
        helper.succeed();
    }

    /** A hand that holds nothing: going round near the reel it turns the crank, resting there, passing by or reaching over it does not. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void nearHandHasToGoRound(GameTestHelper helper) {
        for (double radius : new double[] {0.05D, 0.15D, 0.3D}) {
            Turned round = crank(circle(radius, CrankTurn.WINDS * 1.0D, 30.0D, 0.05D), 5.0D, true);
            check(helper, Math.abs(round.turns) > 3.9D && round.least > 0.6F && round.average > 0.9F, "a loose circle " + radius + " m wide: " + round);
        }
        Turned rests = crank(time -> new Vec3(0.02D, 0.12D + 0.004D * Math.sin(9.0D * time), 0.004D * Math.sin(7.0D * time)), 6.0D, true);
        check(helper, rests.any == 0.0F, "a hand resting by the reel: " + rests);
        for (double by : new double[] {-0.1D, 0.02D, 0.1D}) {
            Turned passes = crank(time -> new Vec3(0.0D, by, Mth.clamp(time * 0.6D - 0.3D, -0.3D, 0.3D)), 3.0D, true);
            check(helper, passes.any == 0.0F, "a hand passing the reel at " + by + ": " + passes);
            Turned back = crank(time -> new Vec3(0.0D, by, 0.25D * Math.cos(3.0D * time)), 5.0D, true);
            check(helper, back.any == 0.0F, "a hand going to and fro over the reel at " + by + ": " + back);
        }
        helper.succeed();
    }

    /** The palm as the rod has it: moving and turning the rod with the hand on the crank turns no crank. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void crankRidesWithTheRod(GameTestHelper helper) {
        CrankTurn crank = new CrankTurn();
        double turned = 0.0D;
        Vec3 last = null;
        for (int i = 0; i < 60; i++) {
            Quaternionf rod = new Quaternionf().rotateY(i * 0.1F).rotateX(0.5F * (float) Math.sin(i * 0.2D));
            Vec3 axle = new Vec3(i * 0.05D, 1.0D + 0.2D * Math.sin(i * 0.3D), 0.0D);
            Vec3 palm = axle.add(new Vec3(rod.transform(new Vector3f(0.03F, 0.05F, 0.02F))));
            Vec3 from = CrankTurn.inRod(palm, axle, rod);
            Vec3 own = last == null ? Vec3.ZERO : from.subtract(CrankTurn.inRod(last, axle, rod));
            turned += Math.abs(crank.tick(from, own, Poses.TICK));
            last = palm;
        }
        check(helper, turned < 0.01D && crank.share() == 0.0F, "the rod waved about turned the crank by " + turned);
        helper.succeed();
    }

    /** The rod's way: steady while it stands upright, its sweep in full once it leans over, a snap turn left out. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void sweepReadsTheRod(GameTestHelper helper) {
        RodSweep sweep = new RodSweep();
        Random random = new Random(5L);
        Vec3 look = new Vec3(0.0D, 0.0D, 1.0D);
        for (int i = 0; i < 40; i++) {
            Vec3 upright = new Vec3(random.nextGaussian() * 0.05D, 1.0D, random.nextGaussian() * 0.05D);
            check(helper, Math.abs(sweep.tick(upright, look)) < 1.0F, "upright, a tremble is no sweep: " + sweep.heading());
        }
        for (int i = 0; i <= 20; i++) {
            sweep.tick(Poses.facing(new Vec3(0.0D, 0.6D, 0.8D), i * 3.0D), look);
        }
        check(helper, Math.abs(sweep.heading() - 60.0F) < 1.0F, "laid over, its sweep is read: " + sweep.heading());
        sweep.tick(Poses.facing(new Vec3(0.0D, 0.6D, 0.8D), 105.0D), Poses.facing(new Vec3(0.0D, 0.0D, 1.0D), 45.0D));
        check(helper, Math.abs(sweep.heading() - 60.0F) < 1.0F, "a snap turn is no sweep: " + sweep.heading());
        helper.succeed();
    }

    // ---- Helpers ----

    private static void casts(GameTestHelper helper, String what, float least, float most, double off, Poses.Key... keys) {
        casts(helper, what, least, most, off, 0.0D, keys);
    }

    /** {@code keys} cast once, within {@code off} degrees of ahead; {@code start}: the turn they begin at, from which ahead is counted. */
    private static void casts(GameTestHelper helper, String what, float least, float most, double off, double start, Poses.Key... keys) {
        for (double facing : FACINGS) {
            for (int seed = 0; seed < SEEDS; seed++) {
                List<Poses.Told> told = Poses.best(Poses.play(facing, seed, keys));
                check(helper, told.size() == 1, what + " casts once: " + told + " (facing " + facing + ", seed " + seed + ")");
                SwingCast.Cast cast = told.get(0).cast();
                check(helper, cast.power() >= least && cast.power() <= most, what + " casts as hard as it was: " + cast);
                check(helper, Math.abs(Mth.wrapDegrees(cast.yaw() - facing)) <= off,
                        what + " casts ahead (" + facing + "): " + cast);
            }
        }
    }

    private static void castsNothing(GameTestHelper helper, String what, Poses.Key... keys) {
        for (double facing : FACINGS) {
            for (int seed = 0; seed < SEEDS; seed++) {
                List<Poses.Told> told = Poses.best(Poses.play(facing, seed, keys));
                check(helper, told.isEmpty(), what + " casts nothing: " + told + " (facing " + facing + ", seed " + seed + ")");
            }
        }
    }

    private static void strikes(GameTestHelper helper, String what, int times, Poses.Key... keys) {
        for (double facing : FACINGS) {
            for (int seed = 0; seed < SEEDS; seed++) {
                for (double step : new double[] {Poses.FRAME, Poses.TICK}) {
                    List<Double> told = Poses.strikes(Poses.play(step, facing, seed, keys));
                    check(helper, told.size() == times,
                            what + " strikes " + times + " times: " + told + " (facing " + facing + ", seed " + seed + ", every " + step + " s)");
                }
            }
        }
    }

    /** The angler turns round half a circle in {@code seconds} with the rod out, the head {@code lead} seconds ahead of the body. */
    private static Poses.Key[] round(Poses.Key pose, double seconds, double lead) {
        int steps = 30;
        double whole = seconds + lead;
        Poses.Key[] keys = new Poses.Key[steps + 2];
        for (int i = 0; i <= steps; i++) {
            double time = whole * i / steps;
            keys[i] = pose.turned(180.0D * eased((time - lead) / seconds), 180.0D * eased(time / seconds)).at(time);
        }
        keys[steps + 1] = pose.turned(180.0D, 180.0D).at(whole + 0.5D);
        return keys;
    }

    private static double eased(double way) {
        return 0.5D - 0.5D * Math.cos(Math.PI * Mth.clamp(way, 0.0D, 1.0D));
    }

    /** Eight times a second to and fro, half a centimetre at the palm and a degree and a half at the rod. */
    private static Poses.Key[] trembling(Poses.Key pose) {
        Poses.Key[] keys = new Poses.Key[50];
        for (int i = 0; i < keys.length; i++) {
            Vec3 palm = i % 2 == 0 ? pose.palm() : pose.palm().add(0.0D, 0.005D, 0.003D);
            keys[i] = new Poses.Key(i * 0.0625D, palm, pose.up() + (i % 2) * 1.5D, pose.aside() + i % 2, 0.0D, 0.0D, pose.eyes());
        }
        return keys;
    }

    /** What a crank made of a way: turns, its share from the second second on, and the most at any time. */
    private record Turned(double turns, float least, float most, float average, float any) {
    }

    /** A palm going round {@code turns} times a second, tilted out of the crank's plane, its middle {@code off} metres from the axle. */
    private static DoubleFunction<Vec3> circle(double radius, double turns, double tilt, double off) {
        return time -> {
            double angle = 0.7D + Mth.TWO_PI * turns * time;
            double ahead = radius * Math.sin(angle);
            double aslant = tilt * Mth.DEG_TO_RAD;
            return new Vec3(ahead * Math.sin(aslant), off + radius * Math.cos(angle), ahead * Math.cos(aslant));
        };
    }

    private static Turned crank(DoubleFunction<Vec3> way, double seconds) {
        return crank(way, seconds, false);
    }

    /** {@code near}: the hand holds nothing. */
    private static Turned crank(DoubleFunction<Vec3> way, double seconds, boolean near) {
        CrankTurn crank = new CrankTurn();
        if (near) {
            crank.hover();
        }
        float any = 0.0F;
        Random random = new Random(7L);
        double turned = 0.0D;
        Vec3 last = null;
        float least = 1.0F;
        float most = 0.0F;
        float sum = 0.0F;
        int counted = 0;
        for (double time = 0.0D; time <= seconds; time += Poses.TICK) {
            Vec3 noise = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(0.0015D);
            Vec3 palm = way.apply(time).add(noise);
            turned += crank.tick(palm, last == null ? Vec3.ZERO : palm.subtract(last), Poses.TICK);
            last = palm;
            any = Math.max(any, crank.share());
            if (time > 1.5D) {
                least = Math.min(least, crank.share());
                most = Math.max(most, crank.share());
                sum += crank.share();
                counted++;
            }
        }
        return new Turned(turned / Mth.TWO_PI, least, most, sum / counted, any);
    }
}
