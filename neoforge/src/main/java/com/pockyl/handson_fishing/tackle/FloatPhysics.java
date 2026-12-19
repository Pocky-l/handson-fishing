package com.pockyl.handson_fishing.tackle;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The float on the water, the server's only model of it: it rides the surface of its column on a damped spring (so it plops in,
 * bobs once and lies still), is drawn over the water by a pull (the reel, a fish) with a little way of its own, and never leaves
 * the water sideways: at a bank it stops. No vanilla movement in the water, no block collisions: the water's surface is all it
 * rides on. A client never runs it; it is shown the places this gives.
 */
public final class FloatPhysics {
    /** The spring that holds the float at its rest on the surface, and how much of its bob is lost a tick. */
    private static final double SPRING = 0.28D;
    private static final double DAMPING = 0.42D;
    /** Below this the float is taken to lie still, and is set exactly at rest. */
    private static final double STILL = 0.002D;
    /** A fish drags the float: it rests this many times the hook's depth from the fish toward the rod, and closes this share a tick. */
    private static final double DRAG_AHEAD = 0.7D;
    private static final double DRAG_EASE = 0.2D;
    /** From this tension a fish's pull draws the float under, this many blocks deeper per unit of tension above it. */
    private static final float PULL_UNDER_FROM = 0.35F;
    private static final double PULL_UNDER = 0.6D;

    private double rise;
    private Vec3 way = Vec3.ZERO;

    /** A tug on the float, blocks a tick down (negative) or up: a nibble, a landing's plunge. */
    public void kick(double speed) {
        rise += speed;
    }

    /** The float's own way over the water, blocks a tick. */
    public Vec3 way() {
        return way;
    }

    /** Whether the float lies still: no way over the water, no bob. */
    public boolean still() {
        return rise == 0.0D && way.equals(Vec3.ZERO);
    }

    /** Gives the float a way over the water at once: it slides on after a landing. */
    public void push(Vec3 way) {
        this.way = new Vec3(way.x, 0.0D, way.z);
    }

    /** Stops it dead: no way left, no bob. */
    public void stop() {
        way = Vec3.ZERO;
        rise = 0.0D;
    }

    /** Sounds the water under {@code tackle}: how deep its hook can hang, a hand's width off the bottom. */
    static void measure(TackleEntity tackle) {
        double surface = WaterSurface.at(tackle.level(), tackle.position().add(0.0D, 0.2D, 0.0D));
        if (Double.isNaN(surface)) {
            return;
        }
        double floor = WaterSurface.floor(tackle.level(), new Vec3(tackle.getX(), surface - 0.05D, tackle.getZ()));
        tackle.waterDepth = surface - floor;
        tackle.getEntityData().set(TackleEntity.DATA_DEPTH,
                (float) Clamp.clamp(surface - floor - 0.3D, TackleEntity.MIN_DEPTH, TackleEntity.MAX_DEPTH));
    }

    /** Where it rests over {@code x, z}: a pixel into the water, deeper by {@code offset} (negative) under a pull. */
    public static double rest(Level level, double x, double y, double z, double offset) {
        double surface = WaterSurface.at(level, x, y, z);
        return Double.isNaN(surface) ? Double.NaN : surface - TackleEntity.SIT + offset;
    }

    /**
     * One tick on the water. The way eases toward {@code pull} (blocks a tick, level) by {@code grip} of the difference; the float
     * rides its rest, {@code offset} under it. False when it could not go on: the next place is no water (a bank), or it is no
     * longer over water at all; it then keeps its place.
     */
    public boolean tick(TackleEntity tackle, Vec3 pull, double grip, double offset) {
        Level level = tackle.level();
        way = way.add(new Vec3(pull.x - way.x, 0.0D, pull.z - way.z).scale(grip));
        if (way.lengthSqr() < STILL * STILL && pull.lengthSqr() < STILL * STILL) {
            way = Vec3.ZERO;
        }
        double x = tackle.getX() + way.x;
        double z = tackle.getZ() + way.z;
        boolean free = true;
        if (!way.equals(Vec3.ZERO) && !WaterSurface.open(level, x, tackle.getY() + 0.1D, z)) {
            // The bank: it goes no further this way.
            way = Vec3.ZERO;
            x = tackle.getX();
            z = tackle.getZ();
            free = false;
        }
        double rest = rest(level, x, tackle.getY() + 0.3D, z, offset);
        if (Double.isNaN(rest)) {
            return false;
        }
        double y = tackle.getY();
        rise += (rest - y) * SPRING;
        rise -= rise * DAMPING;
        y += rise;
        if (Math.abs(rest - y) < STILL && Math.abs(rise) < STILL) {
            // Still: exactly at rest, so a float on calm water does not creep.
            y = rest;
            rise = 0.0D;
        }
        tackle.setPos(x, y, z);
        return free;
    }

    /**
     * A fish has the hook: the float on the line above its mouth stays on the water and is dragged along behind it, a little toward
     * the rod (the line runs from the rod through it to the fish), drawn under by the line's {@code tension} and back up as it
     * eases, never further from the mouth than the leader.
     */
    public void drag(TackleEntity tackle, Vec3 mouth, float tension) {
        if (tackle.spoon()) {
            // No float: the spoon is in the fish's mouth, the line runs straight to it.
            way = Vec3.ZERO;
            rise = 0.0D;
            tackle.setPos(mouth.x, mouth.y, mouth.z);
            return;
        }
        Level level = tackle.level();
        double depth = tackle.depth();
        double surface = WaterSurface.at(level, tackle.position().add(0.0D, 0.2D, 0.0D));
        if (Double.isNaN(surface)) {
            surface = WaterSurface.at(level, mouth.x, mouth.y + depth, mouth.z);
            if (Double.isNaN(surface)) {
                surface = mouth.y + depth;
            }
        }
        surface -= TackleEntity.SIT;
        // A float is light: the fish's pull draws it under, the harder the deeper; let go, it bobs back up.
        double under = Math.max(0.0D, tension - PULL_UNDER_FROM) * PULL_UNDER;
        Vec3 over = new Vec3(mouth.x, surface - under, mouth.z);
        Vec3 anchor = tackle.lineAnchor();
        if (anchor != null) {
            Vec3 rod = anchor.subtract(mouth).multiply(1.0D, 0.0D, 1.0D);
            Vec3 ahead = rod.lengthSqr() > 1.0E-4D ? over.add(rod.normalize().scale(depth * DRAG_AHEAD)) : over;
            if (WaterSurface.open(level, ahead.x, surface - 0.1D, ahead.z)) {
                // Never onto the bank: there it stays over the fish.
                over = ahead;
            }
        }
        Vec3 from = tackle.position();
        // Dragged, not set: it trails the fish through the water.
        Vec3 dragged = from.lerp(over, DRAG_EASE);
        Vec3 want = new Vec3(dragged.x, surface, dragged.z);
        Vec3 line = want.subtract(mouth);
        double length = line.length();
        double leader = depth + 0.1D;
        if (length > leader) {
            want = mouth.add(line.scale(leader / length));
        }
        if (want.y > surface - under) {
            want = new Vec3(want.x, from.y + (surface - under - from.y) * 0.35D, want.z);
        }
        way = new Vec3(want.x - from.x, 0.0D, want.z - from.z);
        rise = 0.0D;
        tackle.setPos(want.x, want.y, want.z);
    }

    /**
     * A line of fixed length from {@code tip} holds the float: further out, it is drawn in over the water toward the tip. False when
     * the line cannot reach the water from there, or the way in is no water: the line lifts it out.
     */
    public boolean holdOnLine(TackleEntity tackle, Vec3 tip, double line) {
        Vec3 at = tackle.position();
        double drop = tip.y - at.y;
        if (at.distanceTo(tip) <= line) {
            return true;
        }
        if (Math.abs(drop) >= line) {
            return false;
        }
        double reach = Math.sqrt(line * line - drop * drop);
        Vec3 flat = new Vec3(at.x - tip.x, 0.0D, at.z - tip.z);
        double out = flat.length();
        if (out <= reach || out < 1.0E-6D) {
            return true;
        }
        Vec3 to = new Vec3(tip.x, at.y, tip.z).add(flat.scale(reach / out));
        if (!WaterSurface.open(tackle.level(), to.x, at.y + 0.1D, to.z)) {
            return false;
        }
        Vec3 along = flat.scale(1.0D / out);
        double away = way.dot(along);
        if (away > 0.0D) {
            way = way.subtract(along.scale(away));
        }
        tackle.setPos(to.x, at.y, to.z);
        return true;
    }
}
