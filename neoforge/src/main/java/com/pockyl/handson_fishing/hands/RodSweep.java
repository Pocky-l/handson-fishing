package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.port.Clamp;

/**
 * The way a rod is held over, for the sweep against a running fish. A rod's level way says nothing while it stands nearly
 * upright, where a tremble turns it by half a circle: there the last way stands, and it takes the rod's again as it leans over.
 * A snap turn of the game is left out, so the way is not a compass bearing: only its change means something, which is all the
 * server reads.
 */
public final class RodSweep {
    /** How far a rod leans (its level part, a sine) before its way counts at all, and from where it counts in full. */
    public static final double LEANS = 0.2D;
    public static final double LEANS_OVER = 0.4D;
    /** A snap turn turns the rod by as much as the look, to these degrees. */
    private static final double SNAP_ALIKE = 10.0D;
    private static final double SNAP_LEANS = 0.05D;

    private boolean known;
    private double heading;
    private double snaps;
    private double lastLook;
    private double lastRod;
    private double lastLean;

    /** The rod's way this tick, degrees as a look's yaw; {@code rod} and {@code look} in world axes. */
    public float tick(Vec3 rod, Vec3 look) {
        if (!Turns.finite(rod) || !Turns.finite(look) || rod.lengthSqr() < 1.0E-12D) {
            return heading();
        }
        double lookYaw = Turns.yaw(look);
        double rodYaw = Turns.yaw(rod);
        double lean = rod.horizontalDistance() / rod.length();
        if (!known) {
            known = true;
            heading = lean < LEANS ? lookYaw : rodYaw;
            snaps = 0.0D;
        } else {
            double looked = Mth.wrapDegrees(lookYaw - lastLook);
            double turned = Mth.wrapDegrees(rodYaw - lastRod);
            if (Math.abs(looked) >= Turns.SNAP && lean >= SNAP_LEANS && lastLean >= SNAP_LEANS && Math.abs(turned - looked) <= SNAP_ALIKE) {
                snaps += looked;
            }
            double share = Clamp.clamp((lean - LEANS) / (LEANS_OVER - LEANS), 0.0D, 1.0D);
            heading += Mth.wrapDegrees(rodYaw - snaps - heading) * share;
        }
        lastLook = lookYaw;
        lastRod = rodYaw;
        lastLean = lean;
        return heading();
    }

    public float heading() {
        return (float) Mth.wrapDegrees(heading);
    }

    public void reset() {
        known = false;
    }
}
