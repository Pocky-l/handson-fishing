package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * Where the water's surface is, as the game draws it: a column's top water block, its height at a point of the block taken
 * between its four corners the way the water renderer averages them, so a float rides the surface the player sees, on a still
 * pond as on a sloping stream. Lava counts as water here (its renderer averages the same way): a float rides it too, and where the
 * tackle first comes to lava it is turned back unless a lava-proof hook is on ({@link LavaRoll#fishes}). Both sides use it (the
 * server to float the tackle, a client for its rings and drops).
 */
public final class WaterSurface {
    /** How many blocks up and down the column is followed at most. */
    private static final int REACH = 8;

    private WaterSurface() {
    }

    /** Whether {@code pos} holds water or lava: a liquid a float rides. */
    public static boolean water(BlockGetter level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) || fluid.is(FluidTags.LAVA);
    }

    /** Whether {@code pos} holds lava. */
    public static boolean lava(BlockGetter level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.LAVA);
    }

    /** Whether the liquid at {@code pos}, or right under it, is lava: what a float there rides. */
    public static boolean onLava(BlockGetter level, BlockPos pos) {
        return lava(level, pos) || !water(level, pos) && lava(level, pos.below());
    }

    /** Whether a float can be at {@code x, y, z}: water there, or air over water (it rides the top). */
    public static boolean open(BlockGetter level, double x, double y, double z) {
        BlockPos at = BlockPos.containing(x, y, z);
        return water(level, at) || water(level, at.below()) && level.getBlockState(at).getCollisionShape(level, at).isEmpty();
    }

    /** The surface over {@code at} (its block's column, or the one under it), NaN where there is no water. */
    public static double at(BlockGetter level, Vec3 at) {
        return at(level, at.x, at.y, at.z);
    }

    public static double at(BlockGetter level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y, z).mutable();
        if (!water(level, pos)) {
            pos.move(Direction.DOWN);
            if (!water(level, pos)) {
                return Double.NaN;
            }
        }
        TagKey<Fluid> liquid = liquid(level, pos);
        for (int i = 0; i < REACH && level.getFluidState(pos.above()).is(liquid); i++) {
            pos.move(Direction.UP);
        }
        double u = Mth.clamp(x - pos.getX(), 0.0D, 1.0D);
        double v = Mth.clamp(z - pos.getZ(), 0.0D, 1.0D);
        float own = height(level, pos, liquid);
        float north = height(level, pos.north(), liquid);
        float south = height(level, pos.south(), liquid);
        float east = height(level, pos.east(), liquid);
        float west = height(level, pos.west(), liquid);
        float nw = corner(level, liquid, own, north, west, pos.north().west());
        float ne = corner(level, liquid, own, north, east, pos.north().east());
        float sw = corner(level, liquid, own, south, west, pos.south().west());
        float se = corner(level, liquid, own, south, east, pos.south().east());
        double top = Mth.lerp(u, nw, ne);
        double bottom = Mth.lerp(u, sw, se);
        return pos.getY() + Mth.lerp(v, top, bottom);
    }

    /** The bottom under {@code in}: the top of the first block down that is no water (or lava; at most {@link #REACH} down). */
    public static double floor(BlockGetter level, Vec3 in) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(in).mutable();
        for (int i = 0; i < REACH && water(level, pos.below()); i++) {
            pos.move(Direction.DOWN);
        }
        return pos.getY();
    }

    /** The lava's tag where {@code pos} holds lava, else the water's. */
    private static TagKey<Fluid> liquid(BlockGetter level, BlockPos pos) {
        return lava(level, pos) ? FluidTags.LAVA : FluidTags.WATER;
    }

    /**
     * The liquid renderer's height of one block in {@code liquid}: 1 under more of it, its own level, 0 for open air (or another
     * liquid), -1 for a solid block.
     */
    private static float height(BlockGetter level, BlockPos pos, TagKey<Fluid> liquid) {
        FluidState fluid = level.getFluidState(pos);
        if (fluid.is(liquid)) {
            return level.getFluidState(pos.above()).is(liquid) ? 1.0F : fluid.getOwnHeight();
        }
        BlockState state = level.getBlockState(pos);
        return state.isSolid() ? -1.0F : 0.0F;
    }

    /** A corner's height as the water renderer averages it: the block, its two neighbours there and the one across. */
    private static float corner(BlockGetter level, TagKey<Fluid> liquid, float own, float side, float other, BlockPos across) {
        if (own >= 1.0F || side >= 1.0F || other >= 1.0F) {
            return 1.0F;
        }
        float[] sum = new float[2];
        if (side > 0.0F || other > 0.0F) {
            float diagonal = height(level, across, liquid);
            if (diagonal >= 1.0F) {
                return 1.0F;
            }
            add(sum, diagonal);
        }
        add(sum, own);
        add(sum, side);
        add(sum, other);
        return sum[1] > 0.0F ? sum[0] / sum[1] : own;
    }

    private static void add(float[] sum, float height) {
        if (height >= 0.8F) {
            sum[0] += height * 10.0F;
            sum[1] += 10.0F;
        } else if (height >= 0.0F) {
            sum[0] += height;
            sum[1] += 1.0F;
        }
    }
}
