package com.pockyl.handson_fishing.tackle;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A cast in the air: a fixed curve from where it left the rod, the speed it left with and, for a pole, the tip its line is tied to.
 * Both sides step the same numbers in the same order (vanilla's flight: gravity 0.03 a tick, air keeps 0.92 of the speed; a pole's
 * line no longer than it is; a reel's line run out to its end stops the float, which then drops), so a client draws the very path the server flies and the cast never jumps. Where the curve meets a
 * block or the water the flight ends, on each side by itself; the server then moves the tackle.
 */
public final class CastFlight {
    private static final double GRAVITY = 0.03D;
    private static final double AIR = 0.92D;

    /**
     * Where the cast left from and how fast; {@code tether}: a pole's tip with the line's length, or null for a reel's line, which runs
     * free until {@code line} blocks (level) from the start are out (0: no end).
     */
    public record Launch(Vec3 start, Vec3 velocity, @Nullable Vec3 tether, double line) {
        public CompoundTag write() {
            CompoundTag tag = new CompoundTag();
            putVec(tag, "start", start);
            putVec(tag, "velocity", velocity);
            if (tether != null) {
                putVec(tag, "tether", tether);
            }
            tag.putDouble("line", line);
            return tag;
        }

        /** The launch in a synced tag; null for the empty tag of a tackle still on its rod. */
        @Nullable
        public static Launch read(CompoundTag tag) {
            if (!tag.contains("startX")) {
                return null;
            }
            Vec3 tether = tag.contains("tetherX") ? getVec(tag, "tether") : null;
            return new Launch(getVec(tag, "start"), getVec(tag, "velocity"), tether, tag.getDoubleOr("line", 0.0D));
        }

        private static void putVec(CompoundTag tag, String key, Vec3 vec) {
            tag.putDouble(key + "X", vec.x);
            tag.putDouble(key + "Y", vec.y);
            tag.putDouble(key + "Z", vec.z);
        }

        private static Vec3 getVec(CompoundTag tag, String key) {
            return new Vec3(tag.getDoubleOr(key + "X", 0.0D), tag.getDoubleOr(key + "Y", 0.0D), tag.getDoubleOr(key + "Z", 0.0D));
        }
    }

    /** What ended a flight: the water's surface (where the float comes down) or a block. */
    public record Hit(Vec3 at, boolean water, boolean top) {
    }

    private final Launch launch;
    private Vec3 position;
    private Vec3 velocity;
    private int age;
    /** Whether the line has come to its end: from then on the float only drops. */
    private boolean runOut;

    public CastFlight(Launch launch) {
        this.launch = launch;
        this.position = launch.start();
        this.velocity = launch.velocity();
    }

    public Launch launch() {
        return launch;
    }

    public Vec3 position() {
        return position;
    }

    /** The speed now, blocks a tick. */
    public Vec3 velocity() {
        return velocity;
    }

    /** Whether the line has run out to its end on the way (the float checked, dropping). */
    public boolean runOut() {
        return runOut;
    }

    /** Ticks flown. */
    public int age() {
        return age;
    }

    /** One tick of the flight; the position before it is returned, for the caller's look along the way it went. */
    public Vec3 step() {
        Vec3 from = position;
        velocity = velocity.add(0.0D, -GRAVITY, 0.0D);
        position = position.add(velocity);
        if (launch.tether() != null) {
            Vec3 out = position.subtract(launch.tether());
            double distance = out.length();
            if (distance > launch.line() && distance > 1.0E-6D) {
                // The line is out to its length: the float stops on it and drops, never swinging back past the tip.
                Vec3 along = out.scale(1.0D / distance);
                position = launch.tether().add(along.scale(launch.line()));
                velocity = new Vec3(0.0D, Math.min(0.0D, velocity.y), 0.0D);
                double away = velocity.dot(along);
                if (away > 0.0D) {
                    velocity = velocity.subtract(along.scale(away));
                }
                runOut = true;
            }
        } else if (launch.line() > 0.0D) {
            Vec3 out = new Vec3(position.x - launch.start().x, 0.0D, position.z - launch.start().z);
            double distance = out.horizontalDistance();
            if (distance > launch.line()) {
                // The reel's line is all out: it checks the float there, and it drops straight down to the water.
                Vec3 back = out.scale(launch.line() / distance);
                position = new Vec3(launch.start().x + back.x, position.y, launch.start().z + back.z);
                velocity = new Vec3(0.0D, Math.min(0.0D, velocity.y), 0.0D);
                runOut = true;
            }
        }
        velocity = velocity.scale(AIR);
        age++;
        return from;
    }

    /** Steps the flight on to {@code ticks} flown (a client that saw the cast late). */
    public void advanceTo(int ticks) {
        while (age < ticks) {
            step();
        }
    }

    /**
     * Whether the way from {@code from} to the position now meets a block or the water (or lava) first; null when it is clear. The
     * water is met at its surface, the block on the face the flight came to.
     */
    @Nullable
    public Hit hit(Level level, Entity self, Vec3 from) {
        BlockHitResult blocks = level.clip(new ClipContext(from, position, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, self));
        if (blocks.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        Vec3 at = blocks.getLocation();
        boolean water = WaterSurface.water(level, blocks.getBlockPos());
        return new Hit(at, water, blocks.getDirection() == Direction.UP);
    }
}
