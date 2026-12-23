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
import com.pockyl.handson_fishing.hands.HandWay;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.port.Clamp;

/**
 * The free hand at the reel's crank (VR). It needs to grip nothing: going round near the reel turns the crank, a grip there only makes
 * the first bit of a turn count. What that is worth is {@link CrankTurn}'s, once a tick; here is what is seen and felt of it, once
 * a frame: the drawn crank goes round with the hand, however wide or narrow its circle, and the drawn hand stays where the
 * controller is, for one drawn on the knob is harder to turn. A line at its top holds the crank still and knocks at the
 * hand, and so does one turned backwards, which a reel does not go; a fish that takes line draws it back; left, it runs on a moment
 * and stops. Then the crank is {@link CastMotion}'s again.
 */
public final class CrankHand {
    /** Metres from the disc the knob goes round on within which a hand comes to the crank, and beyond which it has left it. */
    private static final double REACH = 0.13D;
    private static final double LEAVES = 0.22D;
    /** Seconds the crank takes to come round to the hand (it began elsewhere, it stood still). */
    private static final double COMES_ROUND = 0.08D;
    /** Degrees a frame the hand may go round and the crank follow at once; more is a hand through the middle. */
    private static final double FOLLOWS = 40.0D;
    /** Degrees a second a fish draws the crank back while the hand only holds it. */
    private static final double CREEPS = 220.0D;
    /** Seconds the crank left alone slows over, and the pace (degrees a second) it stops at. */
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
    private static final HandWay WAY = new HandWay();
    /** The free hand while it is at the crank, whether it turns it yet or not. */
    @Nullable
    private static InteractionHand hand;
    /** Whether the drawn crank goes by the hand: turned, or running out after it. */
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

    private CrankHand() {
    }

    /** Whether {@code at} is near enough to the reel of {@code rod} to take its crank. */
    static boolean reaches(HeldRod rod, WorldHand at) {
        return within(rod, rod.fromAxle(at.position()), REACH);
    }

    private static boolean within(HeldRod rod, Vec3 from, double metres) {
        String reel = rod.reel();
        if (reel == null) {
            return false;
        }
        Vector3fc at = RodAssets.knob(reel);
        double pixel = rod.pixel() / WorldHands.scale() / 16.0D;
        return CrankTurn.fromCrank(from, (at.x() - RodGrip.AXIS) * pixel, Math.hypot(at.y() - RodGrip.AXLE_Y, at.z() - RodGrip.AXLE_Z) * pixel) <= metres;
    }

    /** The hand shut at the crank: it means it from the first bit of a turn on. */
    static void grip(HeldRod rod, WorldHand rodHand, WorldHand at) {
        if (hand != at.hand()) {
            comes(rod, rodHand, at);
        }
        if (TURN.hovers()) {
            TURN.hold();
            begins(rod);
        }
    }

    private static void comes(HeldRod rod, WorldHand rodHand, WorldHand at) {
        hand = at.hand();
        TURN.reset();
        TURN.hover();
        TURN.tick(rod.fromAxle(rodHand, at.position()), Vec3.ZERO, 0.0D);
    }

    /** The hand turns the crank from here on. */
    private static void begins(HeldRod rod) {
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
        ours = true;
        last = RodGrip.crankDegrees(TURN.angle(), knob);
        way = last;
        pushed = 0.0D;
        RodFeel.feel(hand, HandFeel.TICK, 1.0F);
    }

    /** The hand left the crank, or it has no work any more: it runs out. */
    static void letGo() {
        hand = null;
        TURN.reset();
    }

    /** No hands any more. */
    static void drop() {
        letGo();
        ours = false;
    }

    static boolean isHeldBy(InteractionHand which) {
        return hand == which;
    }

    /**
     * One tick of the free hand {@code at}, wherever it is, the player's feet at {@code feet} and their head at {@code eyes} (metres from
     * there) looking along {@code look}; what its turning is worth against a held button.
     */
    static float tick(HeldRod rod, WorldHand rodHand, @Nullable WorldHand at, Vec3 feet, Vec3 eyes, Vec3 look, double seconds) {
        if (at == null) {
            WAY.reset();
        }
        Vec3 own = at == null ? Vec3.ZERO : WAY.tick(at.position().subtract(feet).scale(1.0D / WorldHands.scale()), eyes, look);
        Vec3 from = at == null ? null : rod.fromAxle(rodHand, at.position());
        if (from == null || !within(rod, from, hand == null ? REACH : LEAVES)) {
            letGo();
            return 0.0F;
        }
        if (hand != at.hand()) {
            comes(rod, rodHand, at);
            return 0.0F;
        }
        boolean hovered = TURN.hovers();
        TURN.ease(Config.vrCrankEase());
        TURN.tick(from, from.subtract(rod.fromAxle(rodHand, at.position().subtract(own.scale(WorldHands.scale())))), seconds);
        if (hovered && !TURN.hovers()) {
            begins(rod);
        }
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
        boolean turns = hand != null && !TURN.hovers();
        WorldHand at = turns ? WorldHands.hand(hand).orElse(null) : null;
        if (rod != null && at != null) {
            turn(tackle, rod.fromAxle(at.position()), locked, dt);
        } else {
            pace = locked ? 0.0D : pace * Math.exp(-dt / RUNS_OUT);
            drawn += pace * dt;
            ours = turns || Math.abs(pace) >= STOPS;
        }
        if (turns && dt > 0.0D) {
            pace += ((drawn - before) / dt - pace) * (1.0D - Math.exp(-dt / PACE_EVEN));
        }
        wasLocked = locked;
        ticks(player);
    }

    private static void turn(@Nullable TackleEntity tackle, Vec3 palm, boolean locked, double dt) {
        double now = RodGrip.crankDegrees(TURN.angleOf(palm), knob);
        if (!TURN.goes()) {
            // The hand rests: the crank stands, however the rod moves by it, and is taken up again where it is. Only a fish draws it.
            last = now;
            way = now;
            drawn -= tackle != null && tackle.slipping() ? CREEPS * CrankTurn.WINDS * dt : 0.0D;
            return;
        }
        double step = Mth.wrapDegrees(now - last);
        last = now;
        double off = Mth.wrapDegrees(drawn - way) - (step - Clamp.clamp(step, -FOLLOWS, FOLLOWS));
        way += step;
        boolean slips = tackle != null && tackle.slipping() && TURN.share() == 0.0F;
        boolean back = step * CrankTurn.WINDS < 0.0D && !slips;
        if (locked || back) {
            pushed += Math.abs(step);
            if (locked && !wasLocked || pushed >= KNOCK) {
                pushed = 0.0D;
                RodFeel.feel(hand, HandFeel.BUMP, 1.0F);
            }
            return;
        }
        pushed = Math.max(0.0D, pushed - Math.abs(step));
        if (slips) {
            drawn -= CREEPS * CrankTurn.WINDS * dt;
            return;
        }
        // By the shortest way round to where the hand is; the turns gone by do not matter.
        double from = drawn;
        drawn = way + off * Math.exp(-dt / COMES_ROUND);
        drawn += 360.0D * Math.round((from + step - drawn) / 360.0D);
        if ((drawn - from) * CrankTurn.WINDS < 0.0D) {
            // It stood while the hand went back: it waits for the hand to come round to it.
            drawn = from;
        }
    }

    private static void ticks(LocalPlayer player) {
        if (Math.abs(drawn - ticked) < TICK) {
            return;
        }
        ticked = drawn;
        if (hand != null && !TURN.hovers()) {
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
