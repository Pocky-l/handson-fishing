package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Level turns of the recognisers, in degrees as the game counts yaw: 0 along +Z, growing to the right. */
final class Turns {
    /**
     * A look that turned this far between two poses was turned by the game (a snap turn), not by a neck: a quick glance makes
     * about 20 degrees in a twentieth of a second.
     */
    static final double SNAP = 20.0D;

    private Turns() {
    }

    static double yaw(Vec3 way) {
        return Math.atan2(-way.x, way.z) * Mth.RAD_TO_DEG;
    }

    /** {@code vec} turned about the vertical, {@code degrees} to the right. */
    static Vec3 turn(Vec3 vec, double degrees) {
        double cos = Math.cos(degrees * Mth.DEG_TO_RAD);
        double sin = Math.sin(degrees * Mth.DEG_TO_RAD);
        return new Vec3(vec.x * cos - vec.z * sin, vec.y, vec.z * cos + vec.x * sin);
    }

    static Vec3 level(Vec3 vec) {
        return new Vec3(vec.x, 0.0D, vec.z);
    }

    static boolean finite(Vec3 vec) {
        return Double.isFinite(vec.x) && Double.isFinite(vec.y) && Double.isFinite(vec.z);
    }

    /** What an average with the time constant {@code over} takes of a new value {@code dt} seconds after the last. */
    static double share(double dt, double over) {
        return 1.0D - Math.exp(-dt / over);
    }
}
