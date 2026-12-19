package com.pockyl.handson_fishing.tackle;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * A float left to lie on the water does not stay pinned: once it has settled a while, the breeze carries it slowly out, away
 * from the banks near it and from the angler on them, and a current takes it along with the flow. It goes a few blocks at most
 * from where it came to rest, slowing as it nears that, and stops at a bank. One per tackle, kept by the wait.
 */
final class Drift {
    /** Ticks a float lies still after settling before the breeze takes it. */
    static final int AFTER = 40;
    /** Blocks a tick it drifts on calm water, and how quickly it takes up that way. */
    static final double SPEED = 0.006D;
    static final double GRIP = 0.04D;
    /** Blocks a tick a current adds, by its own strength. */
    private static final double CURRENT = 0.025D;
    /** Blocks it may drift from where it settled, and the last stretch over which it slows to a stop. */
    static final double REACH = 2.5D;
    private static final double SLOW_OVER = 1.0D;
    /** How far round it looks for banks, and ticks between two looks. */
    private static final int LOOK = 3;
    private static final int LOOK_EVERY = 20;
    /** The angler's own share of the way out, beside the banks'. */
    private static final double FROM_ANGLER = 0.6D;

    private Vec3 from;
    private Vec3 heading = Vec3.ZERO;
    private int looked = -LOOK_EVERY;

    /** Starts over from where the float lies now. */
    void reset(TackleEntity tackle) {
        from = tackle.position();
        heading = Vec3.ZERO;
        looked = -LOOK_EVERY;
    }

    /** The way the water carries the float this tick, blocks level; nothing in its first ticks or once it has gone its reach. */
    Vec3 pull(TackleEntity tackle, int ticks) {
        if (from == null) {
            reset(tackle);
        }
        if (ticks < AFTER) {
            return Vec3.ZERO;
        }
        if (ticks - looked >= LOOK_EVERY) {
            looked = ticks;
            heading = heading(tackle);
        }
        double gone = tackle.position().subtract(from).horizontalDistance();
        double left = Clamp.clamp((REACH - gone) / SLOW_OVER, 0.0D, 1.0D);
        return heading.scale(SPEED).add(flow(tackle)).scale(left);
    }

    /** Out from the banks round the float and from the angler, level and of length 1; nothing in open water with no one near. */
    private static Vec3 heading(TackleEntity tackle) {
        Vec3 at = tackle.position();
        Vec3 away = Vec3.ZERO;
        for (int i = 0; i < 16; i++) {
            float angle = Mth.TWO_PI * i / 16.0F;
            double dx = Mth.cos(angle);
            double dz = Mth.sin(angle);
            for (int r = 1; r <= LOOK; r++) {
                if (!WaterSurface.open(tackle.level(), at.x + dx * r, at.y + 0.1D, at.z + dz * r)) {
                    // A bank this way: the nearer, the harder it turns the float away.
                    away = away.subtract(dx / r, 0.0D, dz / r);
                    break;
                }
            }
        }
        Player angler = tackle.angler();
        if (angler != null) {
            Vec3 fromAngler = new Vec3(at.x - angler.getX(), 0.0D, at.z - angler.getZ());
            if (fromAngler.lengthSqr() > 1.0E-4D) {
                away = away.add(fromAngler.normalize().scale(FROM_ANGLER));
            }
        }
        return away.lengthSqr() < 1.0E-4D ? Vec3.ZERO : away.normalize();
    }

    /** The current under the float: none on still water. */
    private static Vec3 flow(TackleEntity tackle) {
        BlockPos pos = tackle.blockPosition();
        FluidState water = tackle.level().getFluidState(pos);
        if (water.isEmpty()) {
            pos = pos.below();
            water = tackle.level().getFluidState(pos);
        }
        if (water.isEmpty() || water.isSource()) {
            return Vec3.ZERO;
        }
        Vec3 flow = water.getFlow(tackle.level(), pos);
        return new Vec3(flow.x, 0.0D, flow.z).scale(CURRENT);
    }
}
