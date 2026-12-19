package com.pockyl.handson_fishing.tackle;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Where the water's surface is, as the game draws it: a column's top water block, its height at a point of the block taken
 * between its four corners the way the water renderer averages them, so a float rides the surface the player sees, on a still
 * pond as on a sloping stream. Lava counts as water here (its renderer averages the same way): a float rides it too, and where the
 * tackle first comes to lava it is turned back unless a lava-proof hook is on ({@link LavaRoll#fishes}). Both sides use it (the
 * server to float the tackle, a client for its rings and drops).
 * <p>
 * A cloud float hung in the air makes a cloud ({@link #cloud}): the air round it, flat and a few blocks deep, counts as water for
 * as long as its tackle is out, so the float rides it, a bite comes, the catch is fought and brought in over it as over a pond.
 * Clouds are the server's; a client sees no water there and makes no rings.
 */
public final class WaterSurface {
    /** How many blocks up and down the column is followed at most. */
    private static final int REACH = 8;

    /** How far round the float a cloud reaches, blocks, and how deep it is. */
    static final double CLOUD_REACH = 12.0D;
    static final int CLOUD_DEPTH = 3;

    /** The air a cloud float hangs in: its tackle's id, where it hangs, the top block of the cloud and the surface in it. */
    private record Cloud(int tackleId, double x, double z, int top, double surface) {
    }

    /** The clouds of each world (the server's worlds only); read from any thread, changed on the server's. */
    private static final Map<BlockGetter, List<Cloud>> CLOUDS = Collections.synchronizedMap(new WeakHashMap<>());
    /** How many clouds there are in all: none almost always, and then nothing is looked up. */
    private static volatile int clouds;

    private WaterSurface() {
    }

    /** A cloud for the tackle {@code tackleId}, its surface at {@code surface}: the air round it is ridden as water from now. */
    static void cloud(Level level, int tackleId, Vec3 surface) {
        clear(level, tackleId);
        CLOUDS.computeIfAbsent(level, world -> new CopyOnWriteArrayList<>())
                .add(new Cloud(tackleId, surface.x, surface.z, Mth.floor(surface.y), surface.y));
        clouds++;
    }

    /** The cloud of the tackle {@code tackleId} is gone (none: nothing happens). */
    static void clear(Level level, int tackleId) {
        List<Cloud> list = clouds == 0 ? null : CLOUDS.get(level);
        if (list != null && list.removeIf(cloud -> cloud.tackleId() == tackleId)) {
            clouds--;
        }
    }

    /** The cloud that makes the air at {@code pos} water, null when none does. */
    @Nullable
    private static Cloud cloudAt(BlockGetter level, BlockPos pos) {
        if (clouds == 0) {
            return null;
        }
        List<Cloud> list = CLOUDS.get(level);
        if (list == null) {
            return null;
        }
        for (Cloud cloud : list) {
            if (pos.getY() > cloud.top() || pos.getY() <= cloud.top() - CLOUD_DEPTH) {
                continue;
            }
            double dx = pos.getX() + 0.5D - cloud.x();
            double dz = pos.getZ() + 0.5D - cloud.z();
            if (dx * dx + dz * dz <= CLOUD_REACH * CLOUD_REACH && level.getBlockState(pos).isAir()) {
                return cloud;
            }
        }
        return null;
    }

    /**
     * Whether {@code at} is over a drop: nothing but air there and for {@code blocks} blocks under it. Where a cloud float stops in
     * the air over ground or water this near, it falls to it as any float.
     */
    static boolean overDrop(BlockGetter level, Vec3 at, int blocks) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
        for (int i = 0; i <= blocks; i++, pos.move(Direction.DOWN)) {
            if (!level.getBlockState(pos).isAir()) {
                return false;
            }
        }
        return true;
    }

    /** Whether {@code pos} holds water or lava, or is the air of a cloud: what a float rides. */
    public static boolean water(BlockGetter level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) || fluid.is(FluidTags.LAVA) || cloudAt(level, pos) != null;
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
        if (level.getFluidState(pos).isEmpty()) {
            // A cloud: flat, at the height its float hangs.
            Cloud cloud = cloudAt(level, pos);
            return cloud == null ? Double.NaN : cloud.surface();
        }
        TagKey<Fluid> liquid = liquid(level, pos);
        for (int i = 0; i < REACH && level.getFluidState(pos.above()).is(liquid); i++) {
            pos.move(Direction.UP);
        }
        double u = Clamp.clamp(x - pos.getX(), 0.0D, 1.0D);
        double v = Clamp.clamp(z - pos.getZ(), 0.0D, 1.0D);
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
