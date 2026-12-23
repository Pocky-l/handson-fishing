package com.pockyl.handson_fishing.client.rod;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.WorldHands;

import java.util.HashMap;
import java.util.Map;

/**
 * The rig in the water as a body with weight and inertia: the float's place, its lean and the leader's trail each hang on a
 * damped spring toward what the line and the fish ask of them. They gather speed, carry it a little past and settle, so a
 * pull, a let-go or a fish turning moves the float and what hangs under it the way a weighted thing in water moves, never in
 * steps. Per bobber, stepped by the frame's real time; a client's own (drawing only, the server decides).
 */
final class RigMotion {
    /** Springs (angular frequency a second, damping ratio): the float's place, its lean, the leader under it (the slowest). */
    private static final Spring PLACE = new Spring(11.0F, 0.75F);
    private static final Spring LEAN = new Spring(8.0F, 0.45F);
    private static final Spring TRAIL = new Spring(5.0F, 0.4F);
    /** How fast the float tips over as it lands, a second: about 17 degrees at the first swing. */
    private static final float LAND_ROCK = 2.5F;
    /** A frame longer than this (a hitch, a pause) is stepped as this long, in steps no longer than {@link #STEP}. */
    private static final double MAX_FRAME = 0.1D;
    private static final double STEP = 1.0D / 120.0D;
    private static final Map<Integer, RigMotion> RIGS = new HashMap<>();

    private final Vector3f place = new Vector3f();
    private final Vector3f placeSpeed = new Vector3f();
    /** The place is kept relative to this origin, so float precision holds far from the world's centre. */
    private final Vec3 origin;
    private final Vector3f up;
    private final Vector3f upSpeed = new Vector3f();
    /** Whether the float has had its rock on landing. */
    private boolean rocked;
    private final Vector3f trail;
    private final Vector3f trailSpeed = new Vector3f();
    private long last;
    private double dt;

    private RigMotion(Vec3 origin, Vector3f up, Vector3f trail) {
        this.origin = origin;
        this.up = new Vector3f(up);
        this.trail = new Vector3f(trail);
        this.last = System.nanoTime();
    }

    /** The rig of bobber {@code id} this frame: started where it is asked to be the first time. */
    static RigMotion of(int id, Vec3 place, Vector3f up, Vector3f trail) {
        if (RIGS.size() > 16 && !RIGS.containsKey(id)) {
            // Rigs of bobbers gone.
            RIGS.clear();
        }
        RigMotion rig = RIGS.computeIfAbsent(id, key -> new RigMotion(place, up, trail));
        rig.frame();
        return rig;
    }

    /** The rig of bobber {@code id} is done (the catch is out of the water, or the line is in). */
    static void end(int id) {
        RIGS.remove(id);
    }

    private void frame() {
        if (!WorldHands.isFirstEye()) {
            // VR draws the frame once more for the other eye: the same rig.
            dt = 0.0D;
            return;
        }
        long now = System.nanoTime();
        dt = Math.min(MAX_FRAME, Math.max(0.0D, (now - last) / 1.0E9D));
        last = now;
    }

    /** The float's place, swung toward {@code want}; {@code moving} false sets it there at rest (still water, a cast in flight). */
    Vec3 place(Vec3 want, boolean moving) {
        Vector3f target = new Vector3f((float) (want.x - origin.x), (float) (want.y - origin.y), (float) (want.z - origin.z));
        if (!moving) {
            place.set(target);
            placeSpeed.zero();
        } else {
            PLACE.follow(place, placeSpeed, target, dt);
        }
        return origin.add(place.x, place.y, place.z);
    }

    /** The float's up, swung toward {@code want}. */
    /**
     * The float's first moment on the water after a cast: it tips away from the rod it flew from and rocks back twice before it
     * lies still (the lean's spring settles it).
     */
    void rockOnce(Vector3f fromRodFlat) {
        if (rocked) {
            return;
        }
        rocked = true;
        upSpeed.add(fromRodFlat.x * LAND_ROCK, 0.0F, fromRodFlat.z * LAND_ROCK);
    }

    Vector3f up(Vector3f want) {
        LEAN.follow(up, upSpeed, want, dt);
        return direction(up, want);
    }

    /** Down the leader from the float, swung toward {@code want}. */
    Vector3f trail(Vector3f want) {
        TRAIL.follow(trail, trailSpeed, want, dt);
        return direction(trail, want);
    }

    private static Vector3f direction(Vector3f now, Vector3f fallback) {
        return now.lengthSquared() < 1.0E-6F ? new Vector3f(fallback).normalize() : new Vector3f(now).normalize();
    }

    /** A damped spring: pulled toward its target, slowed by its damping, carried on by its speed. */
    private record Spring(float frequency, float damping) {
        void follow(Vector3f value, Vector3f speed, Vector3f target, double seconds) {
            float stiffness = frequency * frequency;
            float drag = 2.0F * damping * frequency;
            for (double left = seconds; left > 1.0E-6D; left -= STEP) {
                float h = (float) Math.min(STEP, left);
                Vector3f pull = new Vector3f(target).sub(value).mul(stiffness).sub(new Vector3f(speed).mul(drag));
                speed.add(pull.mul(h));
                value.add(new Vector3f(speed).mul(h));
            }
        }
    }
}
