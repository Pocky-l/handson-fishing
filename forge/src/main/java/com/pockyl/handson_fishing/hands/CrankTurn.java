package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * A hand turning the reel's crank: the angle its palm goes round, about a centre learnt from the way it goes (nobody
 * turns exactly about the axle, and nobody has to), and from it how much of a held use button the turning is worth. A hand resting
 * on the knob, trembling or moved to and fro turns nothing; a circle drawn aslant counts as a level one.
 *
 * <p>The hand need not hold anything: one that is only near ({@link #hover()}) turns the crank once it has gone round far enough to
 * mean it. Only the way a reel winds in is worth anything ({@link #WINDS}): over the top away from the angler. A reel does not turn back.
 *
 * <p>Fed once a tick while the free hand is at the crank, with the palm in the rod's own frame ({@link #inRod}): moving or
 * turning the rod, walking and turning round then turn no crank. Let go: {@link #reset()}.
 */
public final class CrankTurn {
    /**
     * Radians a second worth a held button: a turn takes a second and an eighth, so a calm turn a second reels in full with some to
     * spare for one that is not even.
     */
    public static final double FULL_RATE = 5.6D;
    /** The way round, as the angle is counted, that winds the line in: the hand goes ahead at the top of its turn. */
    public static final int WINDS = -1;
    /** Turning worth less than this share of a held button is a hand resting; the server takes it for one too. */
    public static final float LEAST_SHARE = 0.15F;
    /** Metres from the centre the hand goes round at: less is trembling, more is a hand that has left the crank. */
    public static final double LEAST_RADIUS = 0.014D;
    public static final double MOST_RADIUS = 0.4D;
    /** How far from the hand the centre is taken to be when it takes hold: a crank's length, toward the axle. */
    private static final double CRANK = 0.07D;
    /** Seconds the centre is learnt over, and the speed (metres a second) under which a hand teaches it less. */
    public static final double LEARN = 0.6D;
    private static final double LEARN_SPEED = 0.1D;
    private static final double RADIUS_OVER = 0.3D;
    /**
     * How flat the way round may be drawn out (its narrower reach against its wider, squared): a circle 75 degrees aslant is a turn, a
     * hand moved to and fro is none.
     */
    private static final double FLAT = 0.05D;
    private static final double FLAT_OVER = 0.35D;
    /** Steps the hand's speed and rate are read over, so that the noise of a resting hand reads as none. */
    private static final int READ_OVER = 3;
    /** Seconds the rate is evened over, and how long a hand has to stand before the reel does: it stops with the hand. */
    public static final double EVEN = 0.08D;
    public static final double PAUSE = 0.04D;
    private static final double STOPS = 0.05D;
    /** Radians a second, and metres a second along the way round, under which the hand stands. */
    private static final double STANDS = 0.8D;
    private static final double STANDS_SPEED = 0.03D;
    /** Radians and metres a resting hand has to go round before it turns the crank, and seconds for that: a tremble never gets there. */
    private static final double SETS_OFF = 0.6D;
    private static final double SETS_OFF_WAY = 0.012D;
    private static final double SETS_OFF_IN = 1.0D;
    /** The same radians for a hand that is only near, and their seconds: over half a turn, more than a hand passing by goes round. */
    private static final double MEANS_IT = 3.4D;
    private static final double MEANS_IT_IN = 2.5D;
    /** Radians in one step that say nothing about the way: the hand went through the centre. */
    private static final double THROUGH = 2.2D;
    private static final double SHORTEST = 0.01D;
    private static final double LONGEST = 0.25D;

    private boolean known;
    private double y;
    private double z;
    private double centreY;
    private double centreZ;
    private double radius;
    private double angle;
    /** The way's reach up, ahead and between, squared and averaged. */
    private double reachY;
    private double reachZ;
    private double reachBoth;
    /** The last steps: where the hand was after each, how far it turned, how long it took. */
    private final double[] lastY = new double[READ_OVER];
    private final double[] lastZ = new double[READ_OVER];
    private final double[] lastTurns = new double[READ_OVER];
    private final double[] lastTimes = new double[READ_OVER];
    private int steps;
    private double rate;
    private boolean turning;
    /** The hand is only near the crank, and has not turned it yet. */
    private boolean hovers;
    private double gone;
    private double stood;
    private double waited;
    private double ease = 1.0D;

    /** {@code palm} from the crank's axle, both in the world in metres, as the rod turned by {@code rod} has it. */
    public static Vec3 inRod(Vec3 palm, Vec3 axle, Quaternionfc rod) {
        Vector3f own = new Quaternionf(rod).conjugate().transform(palm.subtract(axle).toVector3f());
        return new Vec3(own);
    }

    /**
     * The hand this tick.
     *
     * @param palm    metres from the axle in the rod's own frame, the axle along X
     * @param seconds since the last call
     * @return radians the crank turned since, about +X (from +Y toward +Z)
     */
    public double tick(Vec3 palm, double seconds) {
        if (!Turns.finite(palm) || !(seconds >= 0.0D) || seconds > LONGEST) {
            boolean near = hovers;
            reset();
            hovers = near;
            return 0.0D;
        }
        waited += seconds;
        if (!known) {
            take(palm);
            return 0.0D;
        }
        if (waited < SHORTEST) {
            return 0.0D;
        }
        double dt = waited;
        waited = 0.0D;
        y = palm.y;
        z = palm.z;
        int oldest = steps % READ_OVER;
        lastTimes[oldest] = dt;
        double speed = Math.hypot(y - lastY[oldest], z - lastZ[oldest]) / Arrays.stream(lastTimes).sum();
        lastY[oldest] = y;
        lastZ[oldest] = z;
        // Learnt from a hand on the move only: one that rests would draw the centre under itself.
        double pace = Math.min(1.0D, speed / LEARN_SPEED);
        double moved = dt * pace * pace;
        double learnt = Turns.share(moved, LEARN);
        centreY += (y - centreY) * learnt;
        centreZ += (z - centreZ) * learnt;
        double fromY = y - centreY;
        double fromZ = z - centreZ;
        double seen = Turns.share(moved, FLAT_OVER);
        reachY += (fromY * fromY - reachY) * seen;
        reachZ += (fromZ * fromZ - reachZ) * seen;
        reachBoth += (fromY * fromZ - reachBoth) * seen;
        radius += (Math.hypot(fromY, fromZ) - radius) * Turns.share(dt, RADIUS_OVER);
        double before = angle;
        angle = Math.atan2(fromZ, fromY);
        double turned = Mth.wrapDegrees((angle - before) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        if (radius < LEAST_RADIUS || radius > MOST_RADIUS || Math.abs(turned) > THROUGH || flat()) {
            turned = 0.0D;
        }
        even(turned, dt);
        return turned;
    }

    /** Whether the hand goes to and fro rather than round. */
    private boolean flat() {
        double middle = (reachY + reachZ) * 0.5D;
        double apart = Math.hypot((reachY - reachZ) * 0.5D, reachBoth);
        return middle - apart < FLAT * (middle + apart);
    }

    /** The hand is near the crank without holding it: it has to go round well over half a turn before that counts. */
    public void hover() {
        hovers = true;
    }

    /** The hand took hold of the crank: the least turn counts. */
    public void hold() {
        hovers = false;
    }

    /** Whether the hand is only near the crank so far. */
    public boolean hovers() {
        return hovers;
    }

    /** The hand left the crank. */
    public void reset() {
        known = false;
        hovers = false;
        waited = 0.0D;
        rest();
    }

    /** The hand's angle round the crank now, radians as {@link #tick} counts them: where the drawn knob is when it takes hold. */
    public double angle() {
        return angle;
    }

    /** Radians a second, evened out; its sign is the way round. */
    public double rate() {
        return rate;
    }

    /**
     * The angle a palm at {@code palm} has about the centre learnt so far, as {@link #angle()}: between two ticks, for the drawing.
     * The next tick moves the centre along the line to the hand, so the drawn angle runs on across it.
     */
    public double angleOf(Vec3 palm) {
        return Math.atan2(palm.z - centreZ, palm.y - centreY);
    }

    /** How many times faster than it is the turning counts: above 1 for tired arms. */
    public void ease(double factor) {
        ease = factor;
    }

    /** What the turning is worth now, 0 to 1 (a held use button); nothing backwards. */
    public float share() {
        return share(rate * ease);
    }

    public static float share(double rate) {
        double share = rate * WINDS / FULL_RATE;
        return share < LEAST_SHARE ? 0.0F : (float) Math.min(1.0D, share);
    }

    private void take(Vec3 palm) {
        known = true;
        waited = 0.0D;
        y = palm.y;
        z = palm.z;
        double out = Math.hypot(y, z);
        double inward = out < 1.0E-6D ? 0.0D : Math.min(1.0D, CRANK / out);
        centreY = y * (1.0D - inward);
        centreZ = z * (1.0D - inward);
        radius = Math.hypot(y - centreY, z - centreZ);
        angle = Math.atan2(z - centreZ, y - centreY);
        // Taken for a circle until the way shows.
        reachY = radius * radius * 0.5D;
        reachZ = reachY;
        reachBoth = 0.0D;
        Arrays.fill(lastY, y);
        Arrays.fill(lastZ, z);
        Arrays.fill(lastTurns, 0.0D);
        Arrays.fill(lastTimes, 0.0D);
        rest();
    }

    private void even(double turned, double dt) {
        int before = (steps + READ_OVER - 1) % READ_OVER;
        double latest = (turned + lastTurns[before]) / (dt + lastTimes[before]);
        lastTurns[steps++ % READ_OVER] = turned;
        double now = Arrays.stream(lastTurns).sum() / Arrays.stream(lastTimes).sum();
        if (!turning) {
            gone += turned - gone * Turns.share(dt, hovers ? MEANS_IT_IN : SETS_OFF_IN);
            if (gone * WINDS >= (hovers ? MEANS_IT : SETS_OFF) && Math.abs(gone) * radius >= SETS_OFF_WAY) {
                turning = true;
                hovers = false;
                stood = 0.0D;
                rate = now;
            }
            return;
        }
        if (Math.abs(latest) >= STANDS && Math.abs(now) * radius >= STANDS_SPEED) {
            stood = 0.0D;
            rate += (now - rate) * Turns.share(dt, EVEN);
            return;
        }
        stood += dt;
        if (stood > PAUSE) {
            rate -= rate * Turns.share(dt, STOPS);
            if (share() == 0.0F) {
                rest();
            }
        }
    }

    private void rest() {
        turning = false;
        rate = 0.0D;
        gone = 0.0D;
        stood = 0.0D;
    }
}
