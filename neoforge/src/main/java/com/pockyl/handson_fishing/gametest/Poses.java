package com.pockyl.handson_fishing.gametest;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.hands.LiftStrike;
import com.pockyl.handson_fishing.hands.SwingCast;
import com.pockyl.handson_fishing.port.Clamp;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Made-up poses of a player with tracked hands, for the recognisers' tests: a few poses in time, eased from one to the next as a limb
 * moves, read ninety times a second (a headset's frames) with the noise of a real tracker. Places are metres from the feet in the player's own
 * frame (right, up, ahead); the whole series faces any way.
 */
final class Poses {
    static final double TICK = 0.05D;
    static final double FRAME = 1.0D / 90.0D;
    /** The tracker's noise: metres at the palm, degrees at the rod. */
    private static final double PALM_NOISE = 0.0015D;
    private static final double ROD_NOISE = 0.4D;
    static final double STANDING = 1.62D;
    static final double SITTING = 1.15D;

    /**
     * One pose: when, the palm, how far the rod points up (0 ahead, 90 upright, 130 back over the shoulder, below 0 down) and aside
     * (to the right), how far body and head are turned round, and the eyes' height.
     */
    record Key(double time, Vec3 palm, double up, double aside, double body, double look, double eyes) {
        /** The same pose at another time. */
        Key at(double when) {
            return new Key(when, palm, up, aside, body, look, eyes);
        }

        Key turned(double bodyTo, double lookTo) {
            return new Key(time, palm, up, aside, bodyTo, lookTo, eyes);
        }

        Key eyes(double height) {
            return new Key(time, palm, up, aside, body, look, height);
        }
    }

    /** What the recognisers are fed. */
    record Pose(double time, Vec3 palm, Vec3 rod, Vec3 head, Vec3 look) {
    }

    /** A cast told, and when. */
    record Told(double time, SwingCast.Cast cast) {
    }

    private Poses() {
    }

    static Key key(double time, double right, double height, double ahead, double up, double aside) {
        return new Key(time, new Vec3(right, height, ahead), up, aside, 0.0D, 0.0D, STANDING);
    }

    /** The series through {@code keys}, facing {@code facing} (a yaw), held half a second before the first and after the last. */
    static List<Pose> play(double facing, long seed, Key... keys) {
        return play(FRAME, facing, seed, keys);
    }

    /** The same read every {@code step} seconds. */
    static List<Pose> play(double step, double facing, long seed, Key... keys) {
        Random random = new Random(seed);
        double phase = random.nextDouble() * step;
        List<Pose> poses = new ArrayList<>();
        double end = keys[keys.length - 1].time + 0.5D;
        for (double time = keys[0].time - 0.5D + phase; time < end; time += step) {
            poses.add(at(facing, time, random, keys));
        }
        return poses;
    }

    /** The pose at {@code time}, with a tracker's noise unless {@code random} is null. */
    private static Pose at(double facing, double time, @Nullable Random random, Key... keys) {
        int next = 0;
        while (next < keys.length && keys[next].time <= time) {
            next++;
        }
        Key from = keys[Math.max(0, next - 1)];
        Key to = keys[Math.min(keys.length - 1, next)];
        double way = to.time > from.time ? Clamp.clamp((time - from.time) / (to.time - from.time), 0.0D, 1.0D) : 1.0D;
        double eased = 0.5D - 0.5D * Math.cos(Math.PI * way);
        double body = facing + Mth.lerp(eased, from.body, to.body);
        Vec3 palm = from.palm.lerp(to.palm, eased).add(noise(random));
        double up = Mth.lerp(eased, from.up, to.up) + (random == null ? 0.0D : random.nextGaussian() * ROD_NOISE);
        double aside = Mth.lerp(eased, from.aside, to.aside) + (random == null ? 0.0D : random.nextGaussian() * ROD_NOISE);
        Vec3 rod = facing(new Vec3(0.0D, sin(up), cos(up)), body + aside);
        Vec3 look = facing(new Vec3(0.0D, -0.2D, 1.0D), facing + Mth.lerp(eased, from.look, to.look));
        Vec3 head = new Vec3(0.0D, Mth.lerp(eased, from.eyes, to.eyes), 0.0D).add(noise(random));
        return new Pose(time, facing(palm, body), rod, head, look);
    }

    /** The level way the tip really goes at {@code time}, as a yaw, and how fast the point is that a cast is judged by. */
    static double[] tipWay(double facing, double time, Key... keys) {
        Pose before = at(facing, time - 0.002D, null, keys);
        Pose after = at(facing, time + 0.002D, null, keys);
        Vec3 way = after.palm.add(after.rod.scale(0.8D)).subtract(before.palm.add(before.rod.scale(0.8D)));
        Vec3 point = after.palm.add(after.rod.scale(0.6D)).subtract(before.palm.add(before.rod.scale(0.6D)));
        return new double[] {Math.atan2(-way.x, way.z) * Mth.RAD_TO_DEG, point.length() / 0.004D};
    }

    /** The casts told from {@code poses}, the line held from {@code from} until {@code until}. */
    static List<Told> casts(List<Pose> poses, double from, double until) {
        SwingCast swing = new SwingCast();
        List<Told> told = new ArrayList<>();
        double last = poses.get(0).time;
        for (Pose pose : poses) {
            SwingCast.Cast cast = swing.tick(pose.palm, pose.rod, pose.head, pose.look, pose.time >= from && pose.time < until, pose.time - last);
            last = pose.time;
            if (cast != null) {
                told.add(new Told(pose.time, cast));
            }
        }
        return told;
    }

    /** The casts told when the hand opens at the best moment there is in {@code poses}; none when no moment makes one. */
    static List<Told> best(List<Pose> poses) {
        List<Told> best = List.of();
        for (int i = 0; i < poses.size(); i += 3) {
            List<Told> told = casts(poses, -1.0D, poses.get(i).time);
            if (!told.isEmpty() && (best.isEmpty() || told.get(0).cast.power() > best.get(0).cast.power())) {
                best = told;
            }
        }
        return best;
    }

    /** The strikes told from {@code poses}: when. */
    static List<Double> strikes(List<Pose> poses) {
        LiftStrike lift = new LiftStrike();
        List<Double> told = new ArrayList<>();
        double last = poses.get(0).time;
        for (Pose pose : poses) {
            if (lift.tick(pose.palm, pose.rod, pose.head, pose.look, pose.time - last)) {
                told.add(pose.time);
            }
            last = pose.time;
        }
        return told;
    }

    /** {@code own} (right, up, ahead) of someone facing {@code yaw}, in world axes. */
    static Vec3 facing(Vec3 own, double yaw) {
        return new Vec3(-own.x * cos(yaw) - own.z * sin(yaw), own.y, own.z * cos(yaw) - own.x * sin(yaw));
    }

    private static Vec3 noise(@Nullable Random random) {
        return random == null ? Vec3.ZERO : new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).scale(PALM_NOISE);
    }

    private static double sin(double degrees) {
        return Math.sin(degrees * Mth.DEG_TO_RAD);
    }

    private static double cos(double degrees) {
        return Math.cos(degrees * Mth.DEG_TO_RAD);
    }
}
