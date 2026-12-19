package com.pockyl.handson_fishing.life;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * A fish rises to gulp air and takes its time there, as a carp on a warm evening does: it swims up at a slant until its back is
 * at the surface, hangs there nose up for a few seconds, drifting and turning a little, and sips again and again, its mouth
 * breaking the water each time with a small ring, a bloop and a burst bubble; then it sinks back and turns down. Any lively kind,
 * from at most a few blocks down, under open air.
 */
final class GulpGoal extends Goal {
    /** On average a fish gulps once in this many ticks at an activity of 1. */
    private static final int EVERY = 1500;
    /** How deep it may be to rise for air, blocks. */
    private static final int REACH = 4;
    private static final double RISE = 0.045D;
    private static final int RISE_MOST = 100;
    /** How long it hangs at the surface, ticks: at least, and up to this much more. */
    private static final int HOLD = 70;
    private static final int HOLD_MORE = 90;
    /** Ticks between sips (and up to this many more), and how long one sip takes, up and back. */
    private static final int SIP_EVERY = 14;
    private static final int SIP_MORE = 12;
    private static final int SIP = 6;
    /** How far it pushes its mouth up for a sip, blocks. */
    private static final double SIP_UP = 0.07D;
    /** How slowly it drifts on while it hangs there, blocks a tick, and how far it may wander off its heading, degrees a tick. */
    private static final double DRIFT = 0.004D;
    private static final float WANDER = 1.2F;
    /** Nose up while it hangs at the surface, degrees, and how much it nods with each sip. */
    private static final float HOLD_TILT = 32.0F;
    private static final float SIP_NOD = 10.0F;
    /** The sinking back: first tail first, nose still up; then it turns down and swims off. */
    private static final int SINK = 14;
    private static final int DIVE = 22;

    private enum Phase { RISE, HOLD, SINK, DIVE, DONE }

    private final AbstractFish fish;
    private Phase phase = Phase.DONE;
    private Vec3 target = Vec3.ZERO;
    private double surface;
    private int ticks;
    private int hold;
    private int nextSip;
    private float drift;

    GulpGoal(AbstractFish fish) {
        this.fish = fish;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        FishMind mind = FishMind.of(fish);
        long now = fish.level().getGameTime();
        if (!(fish.level() instanceof ServerLevel level) || !FishMind.free(fish) || !fish.isInWater() || mind.startled(now)) {
            return false;
        }
        if (!mind.wantGulp && (now < mind.nextGulp || fish.getRandom().nextFloat() >= Activity.of(level) * Attention.pace(fish) / reducedTickDelay(EVERY))) {
            return false;
        }
        if (!Attention.shows(fish, true)) {
            return false;
        }
        surface = Swim.surface(level, fish.position(), REACH);
        if (Double.isNaN(surface)) {
            return false;
        }
        // Up at a slant ahead, so that it noses up: the body ends with its back at the surface.
        Vec3 ahead = Swim.ahead(fish.getYRot()).scale(0.6D + fish.getRandom().nextDouble() * 0.6D);
        Vec3 up = new Vec3(fish.getX() + ahead.x, rest(), fish.getZ() + ahead.z);
        if (!Swim.water(level, up.add(0.0D, fish.getBbHeight() * 0.5D, 0.0D))) {
            up = new Vec3(fish.getX(), up.y, fish.getZ());
        }
        target = up;
        return true;
    }

    /** Where its feet are while it hangs with its back at the surface. */
    private double rest() {
        return surface - fish.getBbHeight() + 0.03D;
    }

    @Override
    public boolean canContinueToUse() {
        return phase != Phase.DONE && FishMind.free(fish) && fish.isInWater() && !FishMind.of(fish).startled(fish.level().getGameTime());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        phase = Phase.RISE;
        ticks = 0;
    }

    @Override
    public void tick() {
        ticks++;
        switch (phase) {
            case RISE -> rise();
            case HOLD -> hold();
            case SINK -> {
                // Tail first and slowly, the nose coming level: it lets itself down before it swims.
                double down = Swim.water(fish.level(), fish.position().subtract(0.0D, 0.3D, 0.0D)) ? -0.025D : 0.0D;
                Swim.step(fish, Swim.ahead(fish.getYRot()).scale(-0.008D).add(0.0D, down, 0.0D), 0.0F);
                FishMind.tilt(fish, -HOLD_TILT * (1.0F - ticks / (float) SINK));
                if (ticks >= SINK) {
                    next(Phase.DIVE);
                }
            }
            case DIVE -> {
                double down = Swim.water(fish.level(), fish.position().subtract(0.0D, 0.5D, 0.0D)) ? -0.05D : 0.0D;
                double on = 0.03D + 0.03D * ticks / DIVE;
                Swim.glide(fish, Swim.ahead(fish.getYRot()).scale(on).add(0.0D, down, 0.0D), 5.0F);
                if (ticks >= DIVE) {
                    next(Phase.DONE);
                }
            }
            case DONE -> {
            }
        }
    }

    private void rise() {
        Vec3 off = target.subtract(fish.position());
        double distance = off.length();
        if (distance < 0.08D || fish.getY() >= target.y - 0.02D) {
            arrive();
            return;
        }
        if (ticks > RISE_MOST) {
            next(Phase.DONE);
            return;
        }
        // Slower as it nears the top: it comes up to the surface gently, never bumping it.
        double speed = Math.min(RISE, Math.max(0.015D, distance * 0.12D));
        Swim.glide(fish, off.scale(Math.min(speed, distance) / distance), 6.0F);
    }

    /** At the surface: the first gulp, the long stay begins. */
    private void arrive() {
        ServerLevel level = (ServerLevel) fish.level();
        if (Budget.surface(level)) {
            Cues.gulp(level, Swim.mouth(fish), surface, Swim.size(fish));
        }
        FishMind.of(fish).lastGulp = level.getGameTime();
        hold = HOLD + fish.getRandom().nextInt(HOLD_MORE);
        nextSip = SIP_EVERY + fish.getRandom().nextInt(SIP_MORE);
        drift = fish.getRandom().nextBoolean() ? WANDER : -WANDER;
        next(Phase.HOLD);
    }

    /** Hanging at the surface nose up, drifting on a little and turning, its mouth breaking the water now and then. */
    private void hold() {
        ServerLevel level = (ServerLevel) fish.level();
        int sip = ticks - (nextSip - SIP);
        double lift = 0.0D;
        float nod = 0.0F;
        if (sip >= 0 && sip < SIP) {
            // Up and back down: half a sine over the sip.
            float wave = Mth.sin(sip / (float) SIP * Mth.PI);
            lift = SIP_UP * wave;
            nod = SIP_NOD * wave;
            if (sip == SIP / 2 && Budget.surface(level)) {
                Cues.sip(level, Swim.mouth(fish), surface, Swim.size(fish));
            }
        } else if (sip >= SIP) {
            nextSip = ticks + SIP_EVERY + fish.getRandom().nextInt(SIP_MORE);
        }
        if (fish.getRandom().nextInt(40) == 0) {
            drift = -drift;
        }
        float yaw = fish.getYRot() + drift;
        Vec3 on = Swim.ahead(yaw).scale(DRIFT);
        Vec3 next = fish.position().add(on).add(0.0D, fish.getBbHeight() * 0.5D, 0.0D);
        if (!Swim.water(level, next)) {
            on = Vec3.ZERO;
            drift = -drift;
        }
        // Held with its back at the surface: whatever it drifted, it is brought back to its place under it.
        double y = rest() + lift - fish.getY();
        Swim.step(fish, on.add(0.0D, Clamp.clamp(y, -0.05D, 0.05D), 0.0D), 0.0F);
        Swim.face(fish, yaw, WANDER);
        FishMind.tilt(fish, -(HOLD_TILT + nod));
        if (ticks >= hold) {
            next(Phase.SINK);
        }
    }

    private void next(Phase phase) {
        this.phase = phase;
        ticks = 0;
    }

    @Override
    public void stop() {
        FishMind mind = FishMind.of(fish);
        mind.wantGulp = false;
        mind.nextGulp = fish.level().getGameTime() + 600 + fish.getRandom().nextInt(600);
        phase = Phase.DONE;
        FishMind.tilt(fish, 0.0F);
    }
}
