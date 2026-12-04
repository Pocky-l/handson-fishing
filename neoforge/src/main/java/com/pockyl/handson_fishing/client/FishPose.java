package com.pockyl.handson_fishing.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.life.FishMind;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A living fish drawn as a fish moves, which vanilla's fish renderers never do: its body follows the way it swims, nose up as it
 * rises and down as it dives (or held at the slant its life gives it on the server: a gulp, a nip, grubbing at the bottom); it
 * banks into its turns; its tail beats fast as it darts and slowly fans while it hangs still, when it also drifts gently up and
 * down. A leaping fish flies upright along its arc, nose up out of the water and nose down into it, twisting a little, instead of
 * vanilla's fish lying on its side out of water. A fish on a line, a stranded one and a dying one are left as vanilla draws them.
 * Tide's renderer slants its fish by their rise and fall itself: while ours is drawn, it is shown none, so the fish is not slanted
 * twice and keeps the slant its life holds it at.
 */
public final class FishPose {
    /** The furthest a swimming fish slants by its way, a leaping one, and how fast it slants to it: share a tick. */
    private static final float SWIM_PITCH = 40.0F;
    private static final float LEAP_PITCH = 80.0F;
    private static final float PITCH_EASE = 0.22F;
    private static final float LEAP_EASE = 0.5F;
    /** Its speed, blocks a tick, from which its way slants it fully, and under which it is taken as still. */
    private static final double FULL_SPEED = 0.05D;
    private static final double STILL = 0.015D;
    /** Degrees of bank for each degree a tick it turns, the most, and how fast it banks. */
    private static final float BANK = 1.6F;
    private static final float BANK_MOST = 30.0F;
    private static final float BANK_EASE = 0.25F;
    /** How far a leaping fish twists over its flight, degrees, and how fast. */
    private static final float TWIST_MOST = 22.0F;
    private static final float TWIST_RATE = 2.5F;
    /** How fast its tail beats against vanilla's one pace: still, for each block a tick of speed, at most, in the air. */
    private static final float BEAT_STILL = 0.3F;
    private static final float BEAT_SPEED = 14.0F;
    private static final float BEAT_MOST = 2.4F;
    private static final float BEAT_AIR = 2.6F;
    /** How high it drifts up and down while it hangs still, blocks for a cod-size, and how slowly. */
    private static final float HOVER = 0.03F;
    private static final float HOVER_RATE = 0.08F;
    /** Ticks after it was last in water that a fish off the ground is taken as leaping. */
    private static final int LEAP_AFTER_WATER = 60;

    private static final Map<AbstractFish, Pose> POSES = new WeakHashMap<>();
    /** The fish drawn posed right now, and whether each was in water before it was drawn so. */
    private static final Map<Integer, Pose> DRAWN = new HashMap<>();

    private FishPose() {
    }

    /** What a fish's body does, eased from tick to tick: each value now and a tick ago. */
    private static final class Pose {
        int tick = Integer.MIN_VALUE;
        float pitch;
        float pitchO;
        float roll;
        float rollO;
        float beat;
        float beatO;
        float hover;
        float hoverO;
        int wetAt;
        boolean leaping;
        /** It touched dry ground since it was last in water: thrown out or stranded, never a leap. */
        boolean grounded;
        int leapTicks;
        float twistSide = 1.0F;
        boolean wasWet;
        /** Drawn by Tide's renderer, which slants it by its own motion: its motion and pitch hidden from it while drawn. */
        boolean ownSlant;
        Vec3 motion = Vec3.ZERO;
        float xRot;
        float xRotO;
    }

    public static void onPre(RenderLivingEvent.Pre<?, ?> event) {
        if (event.isCanceled() || !(event.getEntity() instanceof AbstractFish fish) || !FishMind.lively(fish) || fish.deathTime > 0
                || fish.level().getEntity(fish.getId()) != fish || led(fish)) {
            // A stand-in drawn by hand (a fish hung on the line, a mounted one) is not in the world and keeps its own pose.
            return;
        }
        Pose pose = POSES.computeIfAbsent(fish, any -> fresh(fish));
        if (pose.tick != fish.tickCount) {
            update(fish, pose);
        }
        if (!fish.isInWater() && !pose.leaping) {
            // Stranded on land: vanilla's flapping on its side.
            return;
        }
        float partial = event.getPartialTick();
        float pitch = Mth.lerp(partial, pose.pitchO, pose.pitch);
        float roll = Mth.lerp(partial, pose.rollO, pose.roll);
        float hover = Mth.lerp(partial, pose.hoverO, pose.hover);
        float yaw = Mth.rotLerp(partial, fish.yBodyRotO, fish.yBodyRot);
        float middle = fish.getBbHeight() * 0.5F;
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        // About the body's middle, across and along the way it faces: the renderer turns it to its heading after this.
        stack.translate(0.0F, middle + hover, 0.0F);
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        stack.mulPose(Axis.XP.rotationDegrees(pitch));
        stack.mulPose(Axis.ZP.rotationDegrees(roll));
        stack.mulPose(Axis.YP.rotationDegrees(yaw));
        stack.translate(0.0F, -middle, 0.0F);
        pose.wasWet = fish.wasTouchingWater;
        if (pose.leaping) {
            // Drawn as in water: upright, its tail as a swimming fish's, not lying on its side (Tide's as well).
            fish.wasTouchingWater = true;
        }
        if (pose.ownSlant) {
            pose.motion = fish.getDeltaMovement();
            pose.xRot = fish.getXRot();
            pose.xRotO = fish.xRotO;
            fish.setDeltaMovement(Vec3.ZERO);
            fish.setXRot(0.0F);
            fish.xRotO = 0.0F;
        }
        DRAWN.put(fish.getId(), pose);
    }

    public static void onPost(RenderLivingEvent.Post<?, ?> event) {
        Pose pose = DRAWN.remove(event.getEntity().getId());
        if (pose != null) {
            event.getPoseStack().popPose();
            LivingEntity entity = event.getEntity();
            entity.wasTouchingWater = pose.wasWet;
            if (pose.ownSlant) {
                entity.setDeltaMovement(pose.motion);
                entity.setXRot(pose.xRot);
                entity.xRotO = pose.xRotO;
            }
        }
    }

    /**
     * The age a posed fish is drawn at instead of its ticks: vanilla's fish beat their tails and sway by their age alone, ours by
     * how fast they swim. NaN for a fish not posed now.
     */
    public static float bob(AbstractFish fish, float partial) {
        Pose pose = DRAWN.get(fish.getId());
        return pose == null ? Float.NaN : Mth.lerp(partial, pose.beatO, pose.beat);
    }

    private static Pose fresh(AbstractFish fish) {
        Pose pose = new Pose();
        pose.beat = fish.tickCount;
        pose.beatO = pose.beat;
        pose.wetAt = fish.tickCount;
        pose.pitch = fish.getXRot();
        pose.pitchO = pose.pitch;
        pose.twistSide = (fish.getId() & 1) == 0 ? 1.0F : -1.0F;
        pose.ownSlant = Tide.isTideEntity(fish);
        return pose;
    }

    /** Once a tick: the way it went this tick sets where its body goes. */
    private static void update(AbstractFish fish, Pose pose) {
        int ticks = pose.tick == Integer.MIN_VALUE ? 1 : Mth.clamp(fish.tickCount - pose.tick, 1, 20);
        pose.tick = fish.tickCount;
        pose.pitchO = pose.pitch;
        pose.rollO = pose.roll;
        pose.beatO = pose.beat;
        pose.hoverO = pose.hover;

        Vec3 way = new Vec3(fish.getX() - fish.xo, fish.getY() - fish.yo, fish.getZ() - fish.zo);
        double speed = way.length();
        boolean wet = fish.isInWater();
        if (wet) {
            pose.wetAt = fish.tickCount;
            pose.grounded = false;
        } else if (fish.onGround()) {
            pose.grounded = true;
        }
        boolean leaping = !wet && !pose.grounded && fish.tickCount - pose.wetAt < LEAP_AFTER_WATER;
        pose.leapTicks = leaping ? pose.leapTicks + ticks : 0;
        if (leaping && !pose.leaping) {
            pose.twistSide = -pose.twistSide;
        }
        pose.leaping = leaping;

        float pitch;
        float roll;
        float ease;
        float beat;
        if (leaping) {
            pitch = Mth.clamp(slant(way, 0.02D), -LEAP_PITCH, LEAP_PITCH);
            roll = pose.twistSide * Math.min(TWIST_MOST, pose.leapTicks * TWIST_RATE);
            ease = LEAP_EASE;
            beat = BEAT_AIR;
        } else {
            float held = fish.getXRot();
            if (Math.abs(held) > 1.5F) {
                // A slant its life holds it at on the server: a gulp, a nip, a dive.
                pitch = held;
            } else if (speed > STILL) {
                pitch = Mth.clamp(slant(way, 0.03D), -SWIM_PITCH, SWIM_PITCH) * (float) Math.min(1.0D, speed / FULL_SPEED);
            } else {
                pitch = 0.0F;
            }
            float turned = Mth.wrapDegrees(fish.yBodyRot - fish.yBodyRotO);
            roll = Mth.clamp(turned * BANK, -BANK_MOST, BANK_MOST);
            ease = PITCH_EASE;
            beat = Mth.clamp(BEAT_STILL + (float) speed * BEAT_SPEED, BEAT_STILL, BEAT_MOST);
        }
        float keep = (float) Math.pow(1.0F - ease, ticks);
        pose.pitch = Mth.lerp(1.0F - keep, pose.pitch, pitch);
        float bankKeep = (float) Math.pow(1.0F - BANK_EASE, ticks);
        pose.roll = Mth.lerp(1.0F - bankKeep, pose.roll, roll);
        pose.beat += beat * ticks;

        // Hanging still in the water it drifts softly up and down.
        float size = Mth.clamp(fish.getBbWidth() / 0.5F, 0.6F, 2.5F);
        boolean still = wet && speed < STILL;
        float sway = still ? Mth.sin(fish.tickCount * HOVER_RATE + fish.getId()) * HOVER * size : 0.0F;
        pose.hover = Mth.lerp(0.15F, pose.hover, sway);
    }

    /** The game's pitch of a fish going {@code way}: down is plus, gentler when it goes nearly straight up or down on the spot. */
    private static float slant(Vec3 way, double least) {
        return (float) (-Mth.atan2(way.y, Math.max(way.horizontalDistance(), least)) * Mth.RAD_TO_DEG);
    }

    private static boolean led(AbstractFish fish) {
        for (TackleEntity tackle : AnglerLink.clientTackles()) {
            if (tackle.fishId() == fish.getId()) {
                return true;
            }
        }
        return false;
    }
}
