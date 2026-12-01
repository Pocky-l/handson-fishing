package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * A fish leaps: it rushes up and breaks out of the water in a short arc, a ring and spray where it leaves, vanilla's splash and a
 * ring where it falls back. Rare, more often for a predator; a fish a predator strikes at may leap away from it. The whole arc is
 * flown in advance, block by block, so a fish never leaps onto a bank or into a wall.
 */
final class LeapGoal extends Goal {
    /** On average a fish leaps once in this many ticks at an activity of 1; a predator in {@link #PREDATOR_EVERY}. */
    private static final int EVERY = 14000;
    private static final int PREDATOR_EVERY = 4500;
    /** How deep it may be to rush up for a leap, blocks. */
    private static final int REACH = 3;
    private static final double RUSH = 0.22D;
    private static final int RUSH_MOST = 14;
    private static final int AIR_MOST = 40;
    /** Mob physics out of water, as vanilla's: gravity, and what is kept of the speed each tick. */
    private static final double GRAVITY = 0.08D;
    private static final double AIR_UP = 0.98D;
    private static final double AIR_ON = 0.91D;
    private static final double WATER_KEEP = 0.9D;
    private static final float[] TURNS = {0.0F, 35.0F, -35.0F, 70.0F, -70.0F, 120.0F, -120.0F, 180.0F};

    /** After it falls back in: it shoots on down along its fall and slows, ticks; how much of its speed it keeps each tick. */
    private static final int SINK = 16;
    private static final double SINK_KEEP = 0.86D;

    private enum Phase { RUSH, AIR, SINK, DONE }

    private final AbstractFish fish;
    private Phase phase = Phase.DONE;
    private Vec3 launch = Vec3.ZERO;
    private Vec3 kick = Vec3.ZERO;
    private Vec3 sink = Vec3.ZERO;
    private double surface;
    private int ticks;

    LeapGoal(AbstractFish fish) {
        this.fish = fish;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        FishMind mind = FishMind.of(fish);
        long now = fish.level().getGameTime();
        if (!(fish.level() instanceof ServerLevel level) || !FishMind.free(fish) || !fish.isInWater()) {
            return false;
        }
        boolean asked = mind.wantLeap;
        if (!asked) {
            int every = fish.getType().builtInRegistryHolder().is(FishMind.PREDATORS) ? PREDATOR_EVERY : EVERY;
            if (mind.startled(now) || now < mind.nextLeap || fish.getRandom().nextFloat() >= Activity.of(level) * Attention.pace(fish) / reducedTickDelay(every)) {
                return false;
            }
        }
        if (!Budget.leapReady(level) || !Attention.shows(fish, true)) {
            return false;
        }
        surface = Swim.surface(level, fish.position(), REACH);
        if (Double.isNaN(surface) || !plan(level, mind.leapFrom)) {
            mind.wantLeap = false;
            return false;
        }
        return true;
    }

    /** Finds a way to leap (away from {@code from} when given, else ahead) whose whole arc is clear and ends in deep enough water. */
    private boolean plan(ServerLevel level, @Nullable Vec3 from) {
        float base = fish.getYRot();
        if (from != null) {
            Vec3 away = fish.position().subtract(from).multiply(1.0D, 0.0D, 1.0D);
            if (away.lengthSqr() > 1.0E-4D) {
                base = Swim.yawOf(away);
            }
        }
        float size = Swim.size(fish);
        double up = 0.38D + 0.04D * Math.min(size, 2.0D) + fish.getRandom().nextDouble() * 0.05D;
        double on = 0.2D + 0.03D * Math.min(size, 2.0D);
        for (float turn : TURNS) {
            Vec3 ahead = Swim.ahead(base + turn);
            Vec3 start = new Vec3(fish.getX() + ahead.x * 0.3D, surface - fish.getBbHeight() - 0.05D, fish.getZ() + ahead.z * 0.3D);
            Vec3 velocity = ahead.scale(on).add(0.0D, up, 0.0D);
            if (Swim.water(level, start.add(0.0D, fish.getBbHeight() * 0.5D, 0.0D)) && clear(level, start, velocity)) {
                launch = start;
                kick = velocity;
                return true;
            }
        }
        return false;
    }

    /** Flies the arc from {@code start}: clear of every block on the way, and down into water at least a block and a half deep. */
    private boolean clear(ServerLevel level, Vec3 start, Vec3 velocity) {
        Vec3 at = start;
        Vec3 speed = velocity;
        boolean out = false;
        for (int tick = 0; tick < AIR_MOST; tick++) {
            at = at.add(speed);
            AABB body = fish.getDimensions(fish.getPose()).makeBoundingBox(at);
            if (!level.noCollision(fish, body)) {
                return false;
            }
            boolean wet = Swim.water(level, at.add(0.0D, fish.getBbHeight() * 0.5D, 0.0D));
            if (!wet) {
                out = true;
                speed = new Vec3(speed.x * AIR_ON, (speed.y - GRAVITY) * AIR_UP, speed.z * AIR_ON);
            } else if (out) {
                // Back in: deep enough not to strike the bottom.
                return Swim.water(level, at.subtract(0.0D, 1.0D, 0.0D)) && Swim.water(level, at.subtract(0.0D, 0.5D, 0.0D));
            } else {
                speed = speed.scale(WATER_KEEP);
            }
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        return phase != Phase.DONE && fish.isAlive() && FishMind.free(fish);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        Budget.leap((ServerLevel) fish.level());
        phase = Phase.RUSH;
        ticks = 0;
    }

    @Override
    public void tick() {
        ticks++;
        ServerLevel level = (ServerLevel) fish.level();
        if (phase == Phase.RUSH) {
            Vec3 off = launch.subtract(fish.position());
            double distance = off.length();
            if (distance < 0.25D || ticks > RUSH_MOST) {
                if (distance > 0.8D) {
                    // Could not get there: no leap from the wrong place.
                    phase = Phase.DONE;
                    return;
                }
                fish.setPos(launch.x, launch.y, launch.z);
                Swim.glide(fish, kick, 180.0F);
                fish.needsSync = true;
                Cues.leapOut(level, launch, surface, Swim.size(fish));
                FishMind.of(fish).lastLeap = level.getGameTime();
                phase = Phase.AIR;
                ticks = 0;
                return;
            }
            Swim.glide(fish, off.scale(Math.min(RUSH, distance) / distance), 30.0F);
            return;
        }
        if (phase == Phase.AIR) {
            // Sent every tick while it flies, so the arc is drawn whole; the body follows the arc.
            fish.needsSync = true;
            FishMind.tilt(fish, Swim.pitchOf(fish.getDeltaMovement()));
            if (ticks > 3 && fish.isInWater()) {
                double in = Swim.surface(level, fish.position(), 2);
                if (!Double.isNaN(in)) {
                    Cues.leapIn(level, fish.position(), in, Swim.size(fish));
                }
                // On down along the fall, nose first, never straight down: the arc goes on under the water.
                Vec3 fall = fish.getDeltaMovement();
                double across = Math.max(fall.horizontalDistance(), 0.06D);
                Vec3 ahead = fall.horizontalDistanceSqr() > 1.0E-6D ? fall.multiply(1.0D, 0.0D, 1.0D).normalize() : Swim.ahead(fish.getYRot());
                sink = ahead.scale(Math.min(across, 0.16D)).add(0.0D, Math.max(fall.y, -0.2D), 0.0D);
                phase = Phase.SINK;
                ticks = 0;
            } else if (ticks > AIR_MOST) {
                phase = Phase.DONE;
            }
            return;
        }
        if (phase == Phase.SINK) {
            Vec3 step = sink;
            Vec3 below = fish.position().add(step).add(0.0D, fish.getBbHeight() * 0.5D - 0.3D, 0.0D);
            if (!Swim.water(level, below)) {
                // The bottom or a bank: it levels out instead of striking it.
                step = new Vec3(step.x * 0.5D, 0.0D, step.z * 0.5D);
            }
            Swim.glide(fish, step, 8.0F);
            sink = sink.scale(SINK_KEEP).add(0.0D, (1.0D - SINK_KEEP) * 0.02D, 0.0D);
            if (ticks >= SINK || fish.horizontalCollision) {
                phase = Phase.DONE;
            }
        }
    }

    @Override
    public void stop() {
        FishMind mind = FishMind.of(fish);
        mind.wantLeap = false;
        mind.leapFrom = null;
        mind.nextLeap = fish.level().getGameTime() + 2400 + fish.getRandom().nextInt(2400);
        phase = Phase.DONE;
        FishMind.tilt(fish, 0.0F);
    }
}
