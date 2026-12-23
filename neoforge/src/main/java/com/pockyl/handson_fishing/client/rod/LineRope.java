package com.pockyl.handson_fishing.client.rod;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The line that hangs from a rod's tip as a short rope in the world: a few points with inertia and gravity (Verlet), the first
 * held at the tip, the last carrying the float (heavy) or the hook, and the hook on its own short line under the float. The tip
 * moves as the rod does in the world (the view turning, walking, jumping, the rod swinging) and the rest follows, swings and
 * settles. Fixed steps of {@link #STEP}, so it behaves the same at any frame rate and lies still at rest.
 *
 * <p>Units are blocks of the world; lengths are given per rope (a held rod's pixel is smaller than the world's).
 */
final class LineRope {
    /** Gravity on the line, blocks per second squared: a weighted float hangs firmly and leans little when the hand speeds up. */
    static final double GRAVITY = 20.0D;
    /** How quickly motion through the air dies, per second: the float trails a little behind a walking angler. */
    static final double AIR_DRAG = 1.0D;
    /**
     * How quickly the swing about the tip dies, per second: a turn sets it swinging a few times, then it hangs still again
     * (at 1.3 a walk at a middling pace flung it about).
     */
    static final double SWING_DAMPING = 2.8D;
    /**
     * How slowly the rope feels the tip, seconds: quicker motion of the hand (steps, view bobbing, small jerks) carries the
     * whole line along as it is, as a real weighted line follows a steady hand; only slower motion sets it swinging.
     */
    static final double TIP_LAG = 0.15D;
    /**
     * Extra drag per second while the line is reeled in: almost all motion dies each step, so the float slides in along its
     * line and comes up under the tip instead of being flung over it (7 still threw it two blocks over the rod).
     */
    static final double REEL_DRAG = 40.0D;
    static final double STEP = 1.0D / 120.0D;
    private static final int MAX_STEPS = 12;
    private static final int ITERATIONS = 8;
    /** Inverse masses: a point of line, the float at the end, the hook at the end of a line without a float. */
    private static final double LINE_POINT = 1.0D;
    private static final double FLOAT_END = 0.12D;
    private static final double HOOK_END = 0.3D;
    /** Longer than this since the last step, or a tip that jumped further, and the rope starts again at rest. */
    private static final long STALE_NANOS = 500_000_000L;
    private static final double JUMP = 3.0D;
    /** A line eased in: blocks a second at the tip, and more by each block still out. */
    private static final double EASED_IN = 1.2D;
    private static final double EASE = 3.0D;

    private final int segments;
    private final double inverseEnd;
    /** The rope's own length now (it shortens while reeled in) and the length it hangs at. */
    private double length;
    private double hang;
    private double reelSpeed;
    /** Whether the reeled-in line slows before the tip ({@link #EASE}); else it comes in at one speed and the float swings over. */
    private boolean easing;
    private final double[] x;
    private final double[] y;
    private final double[] z;
    private final double[] oldX;
    private final double[] oldY;
    private final double[] oldZ;
    /** The hook on its line under the float, when both are on. */
    private final boolean hookUnder;
    private double hookLine;
    private double floatBottom;
    private double hookX;
    private double hookY;
    private double hookZ;
    private double oldHookX;
    private double oldHookY;
    private double oldHookZ;
    private double tipX;
    private double tipY;
    private double tipZ;
    /** The tip as the rope feels it ({@link #TIP_LAG}); the rope is drawn moved by where the tip really is from here. */
    private double feltX;
    private double feltY;
    private double feltZ;
    private long lastNanos;
    private double pending;
    private boolean started;

    /**
     * @param segments  how many pieces the line is made of
     * @param floats    whether a float is at its end (a heavy end), else a hook or nothing
     * @param hooked    whether a hook is on
     */
    LineRope(int segments, boolean floats, boolean hooked) {
        this.segments = segments;
        this.inverseEnd = floats ? FLOAT_END : hooked ? HOOK_END : LINE_POINT;
        this.hookUnder = floats && hooked;
        x = new double[segments + 1];
        y = new double[segments + 1];
        z = new double[segments + 1];
        oldX = new double[segments + 1];
        oldY = new double[segments + 1];
        oldZ = new double[segments + 1];
    }

    /** Whether it has been laid out at a tip yet. */
    boolean started() {
        return started;
    }

    int segments() {
        return segments;
    }

    /** Sets the lengths: the line from tip to its end, the float's height from its tie to its bottom, the hook's line under it. */
    void lengths(double hang, double floatBottom, double hookLine) {
        if (length <= this.hang + 1.0e-9D || !started) {
            length = hang;
        }
        this.hang = hang;
        this.floatBottom = floatBottom;
        this.hookLine = hookLine;
    }

    /** Moves the tip to {@code tip} at {@code nanos} and runs the steps since the last call. */
    void follow(Vec3 tip, long nanos) {
        if (!started || nanos - lastNanos > STALE_NANOS || tip.distanceToSqr(tipX, tipY, tipZ) > JUMP * JUMP) {
            rest(tip);
            lastNanos = nanos;
            return;
        }
        pending += Math.min((nanos - lastNanos) / 1.0e9D, MAX_STEPS * STEP);
        lastNanos = nanos;
        int steps = (int) (pending / STEP);
        pending -= steps * STEP;
        double fromX = tipX;
        double fromY = tipY;
        double fromZ = tipZ;
        double follow = 1.0D - Math.exp(-STEP / TIP_LAG);
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            feltX += (fromX + (tip.x - fromX) * t - feltX) * follow;
            feltY += (fromY + (tip.y - fromY) * t - feltY) * follow;
            feltZ += (fromZ + (tip.z - fromZ) * t - feltZ) * follow;
            step(feltX, feltY, feltZ);
        }
        // Between and after steps the drawn line is moved to where the tip is, so it never leaves the rod.
        tipX = tip.x;
        tipY = tip.y;
        tipZ = tip.z;
    }

    /**
     * Lays the line out from the tip to {@code end} and reels it in from there to its hanging length at {@code speed}; {@code easing}:
     * slower as it nears the tip.
     */
    void reelFrom(Vec3 tip, Vec3 end, double speed, boolean easing, long nanos) {
        rest(tip);
        double far = Math.max(hang, end.distanceTo(tip));
        for (int i = 0; i <= segments; i++) {
            double t = (double) i / segments;
            place(i, tip.x + (end.x - tip.x) * t, tip.y + (end.y - tip.y) * t, tip.z + (end.z - tip.z) * t);
        }
        hookAt(end.x, end.y - floatBottom - hookLine, end.z);
        length = far;
        reelSpeed = speed;
        this.easing = easing;
        lastNanos = nanos;
    }

    /**
     * Lays the line straight from the tip to {@code end}, still, at the length it hangs at: a rig that hung elsewhere is this one's
     * from here on.
     *
     * @param hook where the hook under a float is; null straight under it
     */
    void layOut(Vec3 tip, Vec3 end, @Nullable Vec3 hook, long nanos) {
        rest(tip);
        for (int i = 0; i <= segments; i++) {
            double t = (double) i / segments;
            place(i, tip.x + (end.x - tip.x) * t, tip.y + (end.y - tip.y) * t, tip.z + (end.z - tip.z) * t);
        }
        if (hook != null) {
            hookAt(hook.x, hook.y, hook.z);
        } else {
            hookAt(end.x, end.y - floatBottom - hookLine, end.z);
        }
        lastNanos = nanos;
    }

    /** Pushes the rope's end (and the hook under a float) by {@code vx, vy, vz} blocks a second, as if flicked; it swings and settles. */
    void nudge(double vx, double vy, double vz) {
        if (!started) {
            return;
        }
        oldX[segments] -= vx * STEP;
        oldY[segments] -= vy * STEP;
        oldZ[segments] -= vz * STEP;
        if (hookUnder) {
            oldHookX -= vx * STEP;
            oldHookY -= vy * STEP;
            oldHookZ -= vz * STEP;
        }
    }

    /** Straight down from the tip, still. */
    private void rest(Vec3 tip) {
        started = true;
        pending = 0.0D;
        length = hang;
        tipX = tip.x;
        tipY = tip.y;
        tipZ = tip.z;
        feltX = tip.x;
        feltY = tip.y;
        feltZ = tip.z;
        for (int i = 0; i <= segments; i++) {
            place(i, tip.x, tip.y - hang * i / segments, tip.z);
        }
        hookAt(tip.x, tip.y - hang - floatBottom - hookLine, tip.z);
    }

    private void place(int i, double px, double py, double pz) {
        x[i] = px;
        y[i] = py;
        z[i] = pz;
        oldX[i] = px;
        oldY[i] = py;
        oldZ[i] = pz;
    }

    private void hookAt(double px, double py, double pz) {
        hookX = px;
        hookY = py;
        hookZ = pz;
        oldHookX = px;
        oldHookY = py;
        oldHookZ = pz;
    }

    private void step(double toX, double toY, double toZ) {
        boolean reelingIn = length > hang;
        if (reelingIn) {
            double speed = easing ? Math.min(reelSpeed, EASED_IN + EASE * (length - hang)) : reelSpeed;
            length = Math.max(hang, length - speed * STEP);
        }
        double tipVX = toX - x[0];
        double tipVY = toY - y[0];
        double tipVZ = toZ - z[0];
        x[0] = toX;
        y[0] = toY;
        z[0] = toZ;
        oldX[0] = toX;
        oldY[0] = toY;
        oldZ[0] = toZ;
        double drag = Math.exp(-(reelingIn ? AIR_DRAG + REEL_DRAG : AIR_DRAG) * STEP);
        double swing = Math.exp(-SWING_DAMPING * STEP);
        double fall = GRAVITY * STEP * STEP;
        for (int i = 1; i <= segments; i++) {
            double vx = (x[i] - oldX[i]) * drag;
            double vy = (y[i] - oldY[i]) * drag;
            double vz = (z[i] - oldZ[i]) * drag;
            vx = tipVX + (vx - tipVX) * swing;
            vy = tipVY + (vy - tipVY) * swing;
            vz = tipVZ + (vz - tipVZ) * swing;
            oldX[i] = x[i];
            oldY[i] = y[i];
            oldZ[i] = z[i];
            x[i] += vx;
            y[i] += vy - fall;
            z[i] += vz;
        }
        double piece = length / segments;
        for (int pass = 0; pass < ITERATIONS; pass++) {
            for (int i = 1; i <= segments; i++) {
                double near = i == 1 ? 0.0D : LINE_POINT;
                double far = i == segments ? inverseEnd : LINE_POINT;
                hold(i - 1, i, near, far, piece);
            }
        }
        // Never longer than the line: whatever the passes left over is taken up from the tip outward.
        for (int i = 1; i <= segments; i++) {
            double dx = x[i] - x[i - 1];
            double dy = y[i] - y[i - 1];
            double dz = z[i] - z[i - 1];
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance > piece * 1.01D) {
                double scale = piece * 1.01D / distance;
                x[i] = x[i - 1] + dx * scale;
                y[i] = y[i - 1] + dy * scale;
                z[i] = z[i - 1] + dz * scale;
            }
        }
        if (hookUnder) {
            stepHook(drag, fall);
        }
    }

    /** Keeps two points {@code rest} apart, each moving by its share (inverse mass). */
    private void hold(int a, int b, double inverseA, double inverseB, double rest) {
        double dx = x[b] - x[a];
        double dy = y[b] - y[a];
        double dz = z[b] - z[a];
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double total = inverseA + inverseB;
        if (distance < 1.0e-9D || total <= 0.0D) {
            return;
        }
        double push = (distance - rest) / (distance * total);
        x[a] += dx * push * inverseA;
        y[a] += dy * push * inverseA;
        z[a] += dz * push * inverseA;
        x[b] -= dx * push * inverseB;
        y[b] -= dy * push * inverseB;
        z[b] -= dz * push * inverseB;
    }

    /** The hook under the float: its own little pendulum from the float's bottom, which the line can never stretch past. */
    private void stepHook(double drag, double fall) {
        double vx = (hookX - oldHookX) * drag;
        double vy = (hookY - oldHookY) * drag;
        double vz = (hookZ - oldHookZ) * drag;
        oldHookX = hookX;
        oldHookY = hookY;
        oldHookZ = hookZ;
        hookX += vx;
        hookY += vy - fall;
        hookZ += vz;
        Vec3 bottom = felt(segments).subtract(upAtEnd().scale(floatBottom));
        double dx = hookX - bottom.x;
        double dy = hookY - bottom.y;
        double dz = hookZ - bottom.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance > hookLine && distance > 1.0e-9D) {
            double scale = hookLine / distance;
            hookX = bottom.x + dx * scale;
            hookY = bottom.y + dy * scale;
            hookZ = bottom.z + dz * scale;
        }
    }

    /** A point as simulated, about the felt tip. */
    private Vec3 felt(int i) {
        return new Vec3(x[i], y[i], z[i]);
    }

    /** A point as drawn: carried along by the tip's quick motion the rope has not felt yet. */
    Vec3 point(int i) {
        return new Vec3(x[i] + tipX - feltX, y[i] + tipY - feltY, z[i] + tipZ - feltZ);
    }

    Vec3 end() {
        return point(segments);
    }

    /** The way up along the line at its end: the float hangs along it. */
    Vec3 upAtEnd() {
        Vec3 up = felt(segments - 1).subtract(felt(segments));
        return up.lengthSqr() < 1.0e-12D ? new Vec3(0.0D, 1.0D, 0.0D) : up.normalize();
    }

    Vec3 floatBottomPoint() {
        return end().subtract(upAtEnd().scale(floatBottom));
    }

    Vec3 hook() {
        return new Vec3(hookX + tipX - feltX, hookY + tipY - feltY, hookZ + tipZ - feltZ);
    }

    /** Whether the line is still being reeled in. */
    boolean reeling() {
        return length > hang + 1.0e-6D;
    }
}
