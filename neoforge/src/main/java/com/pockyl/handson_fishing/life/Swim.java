package com.pockyl.handson_fishing.life;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.port.Clamp;
import com.pockyl.handson_fishing.tackle.WaterSurface;

/**
 * How a living fish is swum by hand when its own swimming is too slow or too vague for what it does (a rise to the surface, a
 * dart, a dash): its way set each tick, moved by its own physics (never through a bank), turning as a fish turns. And where the
 * water's surface and bottom are over and under it.
 */
final class Swim {
    private Swim() {
    }

    /** Swims {@code fish} by {@code step} this tick, turning toward the way it goes at most {@code turn} degrees. */
    static void step(WaterAnimal fish, Vec3 step, float turn) {
        fish.getNavigation().stop();
        fish.setDeltaMovement(step);
        if (step.horizontalDistanceSqr() > 1.0E-5D) {
            face(fish, yawOf(step), turn);
        }
    }

    /** Swims {@code fish} by {@code step} as {@link #step}, and slants it with the way it goes: nose up rising, down diving. */
    static void glide(WaterAnimal fish, Vec3 step, float turn) {
        step(fish, step, turn);
        if (step.lengthSqr() > 1.0E-6D) {
            FishMind.tilt(fish, pitchOf(step));
        }
    }

    /** The pitch of a fish going {@code way} (down is plus), gentler when it goes nearly straight up or down on the spot. */
    static float pitchOf(Vec3 way) {
        return (float) (-Mth.atan2(way.y, Math.max(way.horizontalDistance(), 0.035D)) * Mth.RAD_TO_DEG);
    }

    /** Turns {@code fish} toward {@code yaw}, at most {@code turn} degrees. */
    static void face(WaterAnimal fish, float yaw, float turn) {
        float now = Mth.approachDegrees(fish.getYRot(), yaw, turn);
        fish.setYRot(now);
        fish.setYBodyRot(now);
        fish.setYHeadRot(now);
    }

    static float yawOf(Vec3 way) {
        return (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90.0F;
    }

    /** The way a fish faces at {@code yaw}, level. */
    static Vec3 ahead(float yaw) {
        float radians = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(radians), 0.0D, Mth.cos(radians));
    }

    /** How big a fish is beside a cod: its cues grow with it. */
    static float size(WaterAnimal fish) {
        return Clamp.clamp(fish.getBbWidth() / 0.5F, 0.6F, 2.5F);
    }

    /** The front of its body, halfway up. */
    static Vec3 mouth(WaterAnimal fish) {
        return fish.position().add(ahead(fish.getYRot()).scale(fish.getBbWidth() * 0.5D)).add(0.0D, fish.getBbHeight() * 0.5D, 0.0D);
    }

    static boolean water(Level level, Vec3 at) {
        return level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER);
    }

    /**
     * The surface over {@code at} when it lies at most {@code reach} blocks up through water alone and has open air over it (no
     * lily pad, ice or block on it); NaN otherwise.
     */
    static double surface(Level level, Vec3 at, int reach) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
        if (!level.getFluidState(pos).is(FluidTags.WATER)) {
            return Double.NaN;
        }
        for (int up = 0; up <= reach; up++) {
            BlockPos above = pos.above();
            if (!level.getFluidState(above).is(FluidTags.WATER)) {
                return open(level, above) ? WaterSurface.at(level, at.x, pos.getY() + 0.5D, at.z) : Double.NaN;
            }
            pos.move(Direction.UP);
        }
        return Double.NaN;
    }

    /** Whether nothing lies in the air at {@code pos}: no block to bump, no water. */
    static boolean open(Level level, BlockPos pos) {
        return !level.getFluidState(pos).is(FluidTags.WATER) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** The top of the bottom under {@code at} within {@code reach} blocks of water, NaN when there is none that near. */
    static double floor(Level level, Vec3 at, int reach) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
        for (int down = 0; down <= reach; down++) {
            if (!level.getFluidState(pos).is(FluidTags.WATER)) {
                return Double.NaN;
            }
            BlockPos below = pos.below();
            if (!level.getFluidState(below).is(FluidTags.WATER)) {
                BlockState bed = level.getBlockState(below);
                return bed.getCollisionShape(level, below).isEmpty() ? Double.NaN : pos.getY();
            }
            pos.move(Direction.DOWN);
        }
        return Double.NaN;
    }

    /** The block the bottom at {@code at} is made of. */
    static BlockState bed(Level level, Vec3 at) {
        return level.getBlockState(BlockPos.containing(at.x, at.y - 0.5D, at.z));
    }
}
