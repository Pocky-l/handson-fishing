package com.pockyl.handson_fishing.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.client.rod.CastMotion;
import com.pockyl.handson_fishing.client.rod.RodAssets;
import com.pockyl.handson_fishing.hands.CrankTurn;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;

/**
 * The free hand on the reel's crank (VR). What it is worth is {@link CrankTurn}'s, once a tick; here is what is seen and felt of it, once
 * a frame: the drawn crank stands where the hand is on its way round, however wide or narrow the hand goes, and the drawn hand
 * sits on the knob. A line at its top holds the crank still and knocks at the hand; a fish that takes line draws it back; let go,
 * it runs on a moment and stops. Then the crank is {@link CastMotion}'s again.
 */
public final class CrankHand {
    /** Metres from the crank's axle within which a hand takes hold of it. */
    private static final double REACH = 0.25D;
    /** Seconds the drawn hand takes to the knob, and the crank to come round to the hand (it held it elsewhere, it stood still). */
    private static final double CATCH = 0.12D;
    private static final double COMES_ROUND = 0.08D;
    /** Degrees a frame the hand may go round and the crank follow at once; more is a hand through the middle. */
    private static final double FOLLOWS = 40.0D;
    /** Degrees a second a fish draws the crank back while the hand only holds it. */
    private static final double CREEPS = 220.0D;
    /** Seconds the let go crank slows over, and the pace (degrees a second) it stops at. */
    private static final double RUNS_OUT = 0.3D;
    private static final double STOPS = 40.0D;
    /** Seconds the crank's own pace is read over. */
    private static final double PACE_EVEN = 0.08D;
    /** Degrees between two ticks in the hand; every third is one of the ratchet's clicks. */
    private static final double TICK = 30.0D;
    private static final int CLICK = 3;
    /** Degrees the hand pushes round against a crank that stands still between two knocks. */
    private static final double KNOCK = 45.0D;

    private static final CrankTurn TURN = new CrankTurn();
    @Nullable
    private static InteractionHand hand;
    /** Whether the drawn crank goes by the hand: held, or running out after it. */
    private static boolean ours;
    private static Vector3fc knob = new Vector3f();
    /** Degrees: the drawn crank, the hand on its way round (counted on past a turn), and where it was last. */
    private static double drawn;
    private static double way;
    private static double last;
    private static double pace;
    private static double ticked;
    private static int ticks;
    private static double pushed;
    private static boolean wasLocked;
    private static double heldFor;

    private CrankHand() {
    }

    /** Whether {@code at} is near enough to the reel of {@code rod} to take its crank. */
    static boolean reaches(HeldRod rod, WorldHand at) {
        return within(rod, rod.fromAxle(at.position()), REACH);
    }

    /** Whether the hand on the crank is still within {@code metres} of it, the rod held by {@code rodHand}. */
    static boolean near(HeldRod rod, WorldHand rodHand, double metres) {
        WorldHand at = hand == null ? null : WorldHands.hand(hand).orElse(null);
        return at != null && within(rod, rod.fromAxle(rodHand, at.position()), metres);
    }

    private static boolean within(HeldRod rod, Vec3 from, double metres) {
        String reel = rod.reel();
        if (reel == null) {
            return false;
        }
        double across = (RodAssets.knob(reel).x() - RodGrip.AXIS) * rod.pixel() / WorldHands.scale() / 16.0D;
        // From the axle between the drum and the knob: a hand at either is at the crank.
        return from.subtract(Mth.clamp(from.x, Math.min(across, 0.0D), Math.max(across, 0.0D)), 0.0D, 0.0D).length() <= metres;
    }

    /** The hand shut at the crank. */
    static void take(HeldRod rod, WorldHand rodHand, WorldHand at) {
        LocalPlayer player = Minecraft.getInstance().player;
        String reel = rod.reel();
        if (player == null || reel == null) {
            return;
        }
        if (!ours) {
            drawn = CastMotion.crank(player, 1.0F);
            pace = 0.0D;
            ticked = drawn;
        }
        knob = RodAssets.knob(reel);
        hand = at.hand();
        ours = true;
        TURN.reset();
        TURN.tick(rod.fromAxle(rodHand, at.position()), 0.0D);
        last = RodGrip.crankDegrees(TURN.angle(), knob);
        way = last;
        pushed = 0.0D;
        heldFor = 0.0D;
        RodFeel.feel(hand, HandFeel.TICK, 1.0F);
    }

    /** The hand opened, or left the rod: the crank runs out. */
    static void letGo() {
        hand = null;
        TURN.reset();
    }

    /** No hands any more. */
    static void drop() {
        letGo();
        ours = false;
    }

    static boolean isHeld() {
        return hand != null;
    }

    static boolean isHeldBy(InteractionHand which) {
        return hand == which;
    }

    /** One tick of the hand's turning; what it is worth against a held button. */
    static float tick(HeldRod rod, WorldHand rodHand, double seconds) {
        WorldHand at = hand == null ? null : WorldHands.hand(hand).orElse(null);
        if (at == null) {
            return 0.0F;
        }
        TURN.ease(Config.vrCrankEase());
        TURN.tick(rod.fromAxle(rodHand, at.position()), seconds);
        return TURN.share();
    }

    /** Once a frame, after the rod was put where its hand is. */
    static void frame(@Nullable HeldRod rod, double dt) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!ours || player == null) {
            return;
        }
        TackleEntity tackle = AnglerLink.of(player);
        boolean locked = tackle != null && tackle.locked();
        double before = drawn;
        WorldHand at = hand == null ? null : WorldHands.hand(hand).orElse(null);
        if (rod != null && at != null) {
            heldFor += dt;
            turn(tackle, rod.fromAxle(at.position()), locked, dt);
            Vec3 on = rod.world(RodGrip.knobAt(knob, drawn));
            // The fist round the knob, not its front end at it.
            Vec3 fist = on.add(new Vec3(at.direction()).scale(RodGrip.IN_FIST * WorldHands.scale()));
            double caught = Math.min(1.0D, heldFor / CATCH);
            WorldHands.placeHand(hand, at.position().lerp(fist, caught * caught * (3.0D - 2.0D * caught)));
        } else {
            pace = locked ? 0.0D : pace * Math.exp(-dt / RUNS_OUT);
            drawn += pace * dt;
            ours = hand != null || Math.abs(pace) >= STOPS;
        }
        if (hand != null && dt > 0.0D) {
            pace += ((drawn - before) / dt - pace) * (1.0D - Math.exp(-dt / PACE_EVEN));
        }
        wasLocked = locked;
        ticks(player);
    }

    private static void turn(@Nullable TackleEntity tackle, Vec3 palm, boolean locked, double dt) {
        double now = RodGrip.crankDegrees(TURN.angleOf(palm), knob);
        double step = Mth.wrapDegrees(now - last);
        last = now;
        double off = Mth.wrapDegrees(drawn - way) - (step - Mth.clamp(step, -FOLLOWS, FOLLOWS));
        way += step;
        if (locked) {
            pushed += Math.abs(step);
            if (!wasLocked || pushed >= KNOCK) {
                pushed = 0.0D;
                RodFeel.feel(hand, HandFeel.BUMP, 1.0F);
            }
            return;
        }
        pushed = 0.0D;
        if (tackle != null && tackle.slipping() && TURN.share() == 0.0F) {
            drawn -= CREEPS * dt;
            return;
        }
        // By the shortest way round to where the hand is; the turns gone by do not matter.
        double from = drawn;
        drawn = way + off * Math.exp(-dt / COMES_ROUND);
        drawn += 360.0D * Math.round((from + step - drawn) / 360.0D);
    }

    private static void ticks(LocalPlayer player) {
        if (Math.abs(drawn - ticked) < TICK) {
            return;
        }
        ticked = drawn;
        if (hand != null) {
            RodFeel.feel(hand, HandFeel.TICK, 0.7F);
        }
        if (++ticks % CLICK == 0) {
            player.level().playLocalSound(player.getX(), player.getY() + 1.0D, player.getZ(), SoundEvents.TRIPWIRE_CLICK_ON,
                    SoundSource.PLAYERS, 0.14F, 1.5F, false);
        }
    }

    /** Whether the crank of the local player's rod is drawn by their hand now. */
    public static boolean turns() {
        return ours;
    }

    /** The crank's turn by the hand, in degrees about its axle. */
    public static float degrees() {
        return (float) drawn;
    }
}
