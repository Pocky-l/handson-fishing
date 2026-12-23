package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.tackle.TackleView;
import com.pockyl.handson_fishing.port.Clamp;
import com.pockyl.handson_fishing.client.vr.CrankHand;
import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/**
 * How a cast and a reel-in look, per angler on this client: the rod's swing (from the bobber's own wind-up, so every player in
 * view casts alike), the float carried from the rope in the hand into the flight, the line between rod and float, the line
 * reeled back up to its hanging length after a retrieve, and the reel's crank, which runs back while a reel's cast lets line
 * out and turns forward while it is reeled in, ticking as it goes. While a fish is played, the rod leans to it and the line
 * pulls straight with the tension ({@link TackleView#tension}).
 */
@EventBusSubscriber(modid = HandsOnFishing.MOD_ID, value = Dist.CLIENT)
public final class CastMotion {
    /** Ticks after the release the rod takes to come back to rest: a pole's swing, a reel's whip and follow-through. */
    private static final float POLE_FOLLOW = 11.0F;
    private static final float REEL_FOLLOW = 12.0F;
    /** Ticks the rod lifts and settles at a retrieve. */
    private static final float RETRIEVE = 8.0F;
    /** Blocks a second the line comes back at after a retrieve: a pole lifts its float, a reel winds it in. */
    private static final double POLE_REEL_IN = 9.0D;
    private static final double REEL_REEL_IN = 11.0D;
    /** Ticks the flying float is drawn from where it left the rope in the hand to where the bobber really is. */
    private static final float CARRY = 3.0F;
    /** Degrees the crank turns per block of line let out, and at most a tick, so the eye still follows it. */
    private static final float CRANK_PER_BLOCK = 360.0F;
    private static final float CRANK_MAX = 100.0F;
    /** Degrees a tick the crank turns while reeling in. */
    private static final float CRANK_REEL_IN = 50.0F;
    /** The share of a slack line that lies on the water from the float, and how far under the float's tie the water is, px. */
    private static final float LIE_SHARE = 0.35F;
    /**
     * The rod's spring in the hand (degrees): the strike's kick up and a sudden pull's kick down per unit of tension gained in a
     * tick (from a gain of {@link #RUN_JUMP}), its stiffness and damping (about 2.7 swings a second, settling in about two).
     */
    private static final float STRIKE_KICK = 220.0F;
    private static final float RUN_KICK = 900.0F;
    private static final float RUN_JUMP = 0.04F;
    /** A head shake of the fish: the rod snapped down, the tip bent, and a quick shudder fading over {@link #SHUDDER_TICKS}. */
    private static final float SHAKE_KICK = 160.0F;
    private static final float SHAKE_BEND = 3.0F;
    private static final float SHUDDER = 2.4F;
    private static final float SHUDDER_TICKS = 10.0F;
    /** A fish getting away: the rod springs up and straightens. */
    private static final float ESCAPE_KICK = 260.0F;
    private static final float ESCAPE_BEND = 6.0F;
    /**
     * A fish running across the line: the rod is dragged over to its side by {@link #SIDE_ROLL} degrees of roll and
     * {@link #SIDE_YAW} of turn, and as the angler sweeps it against the fish it comes round, step by step with the sweep, to lie
     * over the other way, bending harder ({@link #SIDE_LOAD}, from 0.4 of it). Eased {@link #SIDE_EASE} a tick: never a jump.
     * Turned, the rod springs up ({@link #TURN_KICK}).
     */
    private static final float SIDE_ROLL = 22.0F;
    private static final float SIDE_YAW = 14.0F;
    private static final float SIDE_LOAD = 0.3F;
    private static final float SIDE_EASE = 0.12F;
    private static final float TURN_KICK = 180.0F;
    private static final float TURN_BEND = 3.0F;
    /** The hook near tearing out: the rod shakes this many times harder than at the line's top. */
    private static final float TEARING_TREMBLE = 2.2F;
    private static final float KICK_STIFF = 290.0F;
    private static final float KICK_DAMP = 9.0F;
    private static final int KICK_STEPS = 4;
    /**
     * The rod's bend under a catch ({@link RodBend}, 0 straight, 1 at full load): a fish on the line loads it by
     * {@link #BEND_HOOKED} plus the line's tension, a fish lifted out by its length; a spring a little softer than the kick's
     * (about 1.9 swings a second), set going by the strike and by a sudden pull, so the tip shakes as the fish fights.
     */
    private static final float BEND_HOOKED = 0.3F;
    private static final float BEND_LIFT = 0.35F;
    private static final float BEND_LIFT_PER_BLOCK = 0.45F;
    private static final float BEND_MAX = 1.2F;
    private static final float BEND_STRIKE = 5.0F;
    private static final float BEND_RUN = 30.0F;
    private static final float BEND_STIFF = 140.0F;
    private static final float BEND_DAMP = 13.0F;
    private static final float LIE_DROP = 3.0F;
    /** Blocks a tick the angler must move away from a float on the water before the reel lets line out. */
    private static final double WALK_OUT = 0.03D;
    /** Degrees between two ticks of the ratchet, letting out and reeling in. */
    private static final float CLICK_OUT = 180.0F;
    private static final float CLICK_IN = 90.0F;
    /** How far the float's attach point stands above a floating bobber, in blocks (the bobber renderer's ride). */
    private static final double RIDE = TackleRenderer.RIDE / 16.0D;
    /**
     * A reel's overhead cast: degrees the rod goes back in first person (more turns it out of view and sweeps it and the float
     * through the eyes on the way forward), radians the arm goes up and back in third person (over the shoulder).
     */
    private static final float REEL_BACK = 26.0F;
    private static final float REEL_ARM = -2.0F;
    /** In a tracked hand the drawn way is this much shorter than the line at full length, px: from the float's tie to the bent rod's tip. */
    private static final float HAND_TIES = 4.0F;
    /** The cast line of a pole sags with the slack it has; at most this share of its span. */
    private static final float MAX_SAG = 0.5F;
    /**
     * Playing a fish: degrees the line's full tension pulls the rod down, degrees reeling holds a reel's rod up and lifts a
     * pole, the tension from which the rod trembles, and the most the rod turns toward a fish off to the side.
     */
    private static final float FIGHT_PULL = 14.0F;
    private static final float REEL_LIFT_POSE = 10.0F;
    private static final float POLE_LIFT_POSE = 24.0F;
    private static final float TREMBLE_FROM = 0.55F;
    private static final float MAX_FIGHT_YAW = 18.0F;
    /** The rod held up while the landed catch hangs from it: degrees up and the arm drawn in. */
    private static final float SHOW_PITCH = 14.0F;
    private static final float SHOW_ARM = -0.5F;
    /**
     * Degrees the rod leans in toward the middle of the view while the catch hangs (first person), so the catch hangs clear of the
     * rod instead of behind it: the held rod is drawn over the world.
     */
    private static final float SHOW_ROLL = 28.0F;
    /** A taut line hums: from this tension its middle shakes, at most this many pixels. */
    private static final float HUM_FROM = 0.75F;
    private static final float HUM = 0.6F;

    private static final Map<Integer, Angler> ANGLERS = new HashMap<>();

    private CastMotion() {
    }

    /** A retrieve to show: from where the float was, at what speed the line comes back; {@code tick} tells retrieves apart. */
    record ReelIn(long tick, Vec3 from, double speed) {
    }

    /**
     * The rod in the hand during a cast. First person: degrees tilted back (forward when negative), lifted and drawn back in
     * blocks. Third person: radians the arm turns up and back (negative) or forward and down.
     */
    record HandPose(float pitch, float lift, float back, float arm, float yaw, float roll) {
        HandPose(float pitch, float lift, float back, float arm, float yaw) {
            this(pitch, lift, back, arm, yaw, 0.0F);
        }

        HandPose(float pitch, float lift, float back, float arm) {
            this(pitch, lift, back, arm, 0.0F, 0.0F);
        }
    }

    private static final class Angler {
        WeakReference<TackleEntity> bobber = new WeakReference<>(null);
        boolean pole;
        long retrieveTick = -1L;
        int reelInTicks;
        Vec3 retrieveFrom = Vec3.ZERO;
        double reelSpeed;
        double lastDistance;
        float crank;
        float crankOld;
        float lastClick;
        @Nullable
        Vec3 ropeEnd;
        long ropeEndNanos;
        long seen;
        /** How far the rod is held up for reeling (0-1), eased so it does not jump as the held use repeats. */
        float reelPose;
        float reelPoseOld;
        /** The rod's kick in the hand, degrees up, and its speed: a spring the strike and a fish's sudden pull set going. */
        float kick;
        float kickOld;
        float kickSpeed;
        /** The rod's bend ({@link RodBend}) and its speed. */
        float bend;
        float bendOld;
        float bendSpeed;
        float lastTension;
        int lastShakes;
        int lastEscapes;
        int lastTurns;
        /** How far the rod leans to the right of the view (-1 to 1) for a run across, eased. */
        float lean;
        float leanOld;
        /** The cast whose shakes and escapes are counted. */
        @Nullable
        TackleView countsOf;
        @Nullable
        TackleState lastState;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || Minecraft.getInstance().isPaused()) {
            if (level == null) {
                ANGLERS.clear();
            }
            return;
        }
        long time = level.getGameTime();
        for (Player player : level.players()) {
            Angler angler = ANGLERS.get(player.getId());
            if (angler == null) {
                if (!AnglerLink.fishing(player)) {
                    continue;
                }
                angler = new Angler();
                ANGLERS.put(player.getId(), angler);
            }
            angler.seen = time;
            update(level, player, angler, time);
        }
        ANGLERS.values().removeIf(angler -> time - angler.seen > 100L);
    }

    private static void update(ClientLevel level, Player player, Angler angler, long time) {
        TackleEntity fishing = AnglerLink.of(player);
        TackleEntity was = angler.bobber.get();
        if (was != null && was != fishing && was.isRemoved()) {
            angler.pole = was.pole();
            angler.retrieveFrom = was.position().add(0.0D, was.floats() && !was.winding() ? RIDE : 0.0D, 0.0D);
            angler.reelSpeed = angler.pole ? POLE_REEL_IN : REEL_REEL_IN;
            double distance = was.position().distanceTo(player.getEyePosition());
            angler.reelInTicks = Mth.ceil(distance / angler.reelSpeed * 20.0D) + 1;
            angler.retrieveTick = time;
        }
        angler.bobber = new WeakReference<>(fishing);

        angler.crankOld = angler.crank;
        angler.reelPoseOld = angler.reelPose;
        boolean fighting = fishing != null && fishing.state().fighting();
        boolean reelingIn = fishing != null && fishing.reeling();
        float reelTarget = reelingIn ? 1.0F : 0.0F;
        angler.reelPose += (reelTarget - angler.reelPose) * 0.35F;
        kick(angler, fishing, fighting);
        float turn = 0.0F;
        float click = CLICK_OUT;
        if (fighting) {
            // Reeling a fish in turns the crank; while it runs the drag gives line and the crank stays put.
            angler.lastDistance = 0.0D;
            // The line at its top: the crank does not turn, however the hand pulls.
            if (!fishing.pole() && fishing.reeling() && !fishing.locked() && fishing.state() != TackleState.LIFT) {
                turn = CRANK_REEL_IN;
                click = CLICK_IN;
            }
        } else if (fishing != null && !fishing.pole() && !fishing.winding()) {
            double distance = fishing.position().distanceTo(player.getEyePosition());
            boolean flying = fishing.state() == TackleState.FLIGHT;
            if (reelingIn) {
                // An empty line reeled in over the water.
                turn = CRANK_REEL_IN;
                click = CLICK_IN;
            } else if (flying && distance > angler.lastDistance) {
                turn = -Math.min((float) (distance - angler.lastDistance) * CRANK_PER_BLOCK, CRANK_MAX);
            } else if (!flying && fishing.onWater() && angler.lastDistance > 0.0D && distance > angler.lastDistance + WALK_OUT) {
                // Walking away from a float on the water: the reel lets line out, its ratchet ticking slowly.
                turn = -Math.min((float) (distance - angler.lastDistance) * CRANK_PER_BLOCK, CRANK_MAX);
            }
            angler.lastDistance = distance;
        } else {
            angler.lastDistance = 0.0D;
            if (fishing == null && !angler.pole && angler.retrieveTick >= 0L && time - angler.retrieveTick < angler.reelInTicks) {
                turn = CRANK_REEL_IN;
                click = CLICK_IN;
            }
            if (fishing == null && angler.retrieveTick >= 0L && time - angler.retrieveTick == angler.reelInTicks) {
                // Reeled all the way up: the float swings to the tip and taps it.
                level.playLocalSound(player.getX(), player.getEyeY(), player.getZ(), SoundEvents.WOODEN_BUTTON_CLICK_OFF, SoundSource.PLAYERS,
                        0.12F, 1.8F + level.getRandom().nextFloat() * 0.1F, false);
            }
        }
        if (byHand(player)) {
            // The hand on the crank turns it, clicks and all; it goes on from there when the hand is off.
            angler.crank = CrankHand.degrees();
            angler.crankOld = angler.crank;
            turn = 0.0F;
        }
        angler.crank += turn;
        if (turn == 0.0F) {
            angler.lastClick = angler.crank;
        } else if (Math.abs(angler.crank - angler.lastClick) >= click) {
            angler.lastClick = angler.crank;
            boolean out = turn < 0.0F;
            level.playLocalSound(player.getX(), player.getY() + 1.0D, player.getZ(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS,
                    out ? 0.08F : 0.14F, out ? 2.0F : 1.5F, false);
        }
    }

    /**
     * The rod's spring in the hand: the strike jerks it up, a fish suddenly pulling harder snaps it down toward the water, and
     * either swings past and settles, as a rod with weight on its line does. Stepped a few times a tick, read between ticks.
     */
    private static void kick(Angler angler, @Nullable TackleEntity fishing, boolean fighting) {
        angler.kickOld = angler.kick;
        TackleState state = fishing == null ? null : fishing.state();
        float tension = fishing == null ? 0.0F : TackleView.of(fishing).tension(1.0F);
        angler.bendOld = angler.bend;
        if (state == TackleState.FIGHT && angler.lastState != null && !angler.lastState.fighting()) {
            angler.kickSpeed += STRIKE_KICK;
            angler.bendSpeed += BEND_STRIKE;
        }
        float jump = tension - angler.lastTension;
        if (fighting && jump > RUN_JUMP) {
            angler.kickSpeed -= RUN_KICK * jump;
            angler.bendSpeed += BEND_RUN * jump;
        }
        if (fishing != null) {
            TackleView view = TackleView.of(fishing);
            if (angler.countsOf != view) {
                // A new cast: its counts start afresh, nothing to kick for.
                angler.countsOf = view;
                angler.lastShakes = view.shakes();
                angler.lastEscapes = view.escapes();
                angler.lastTurns = view.turns();
            }
            int shakes = view.shakes();
            if (fighting && shakes != angler.lastShakes) {
                angler.kickSpeed -= SHAKE_KICK;
                angler.bendSpeed += SHAKE_BEND;
            }
            angler.lastShakes = shakes;
            int escapes = view.escapes();
            if (escapes != angler.lastEscapes) {
                // The fish is off: the rod, bent under it, springs up.
                angler.kickSpeed += ESCAPE_KICK;
                angler.bendSpeed -= ESCAPE_BEND;
            }
            angler.lastEscapes = escapes;
            int turns = view.turns();
            if (fighting && turns != angler.lastTurns) {
                // Turned from its run across: the rod, laid over against it, springs back up.
                angler.kickSpeed += TURN_KICK;
                angler.bendSpeed -= TURN_BEND;
            }
            angler.lastTurns = turns;
        }
        angler.leanOld = angler.lean;
        int side = state == TackleState.FIGHT ? fishing.sidePull() : 0;
        // The view's right is the way round the angler a run across to 1 goes: dragged its way, or laid over against it.
        float progress = side == 0 ? 0.0F : fishing.sideProgress();
        // Dragged to the fish's side at first; the angler's sweep brings it round to the other side, as far as they have swept.
        float leanTo = side * (1.0F - 2.0F * progress);
        angler.lean += (leanTo - angler.lean) * SIDE_EASE;
        float load = 0.0F;
        if (state == TackleState.FIGHT) {
            load = BEND_HOOKED + (1.0F - BEND_HOOKED) * tension + (side != 0 ? SIDE_LOAD * (0.4F + 0.6F * progress) : 0.0F);
        } else if (state == TackleState.LIFT) {
            load = BEND_LIFT + BEND_LIFT_PER_BLOCK * (float) HungFish.length(fishing.getId());
        }
        angler.lastTension = tension;
        angler.lastState = state;
        float step = 0.05F / KICK_STEPS;
        for (int i = 0; i < KICK_STEPS; i++) {
            angler.kickSpeed += (-KICK_STIFF * angler.kick - KICK_DAMP * angler.kickSpeed) * step;
            angler.kick += angler.kickSpeed * step;
            angler.bendSpeed += (BEND_STIFF * (load - angler.bend) - BEND_DAMP * angler.bendSpeed) * step;
            angler.bend += angler.bendSpeed * step;
        }
        angler.bend = Clamp.clamp(angler.bend, 0.0F, BEND_MAX);
    }

    /** Whether {@code tackle} is still on its rod, the rod swinging back: the rope in the hand shows it then. */
    static boolean onRod(@Nullable TackleEntity tackle) {
        return tackle != null && tackle.winding();
    }

    /** Whether the float of {@code holder} hangs from the rod although it is cast: the swing back. */
    static boolean holding(@Nullable LivingEntity holder) {
        return holder instanceof Player player && onRod(AnglerLink.of(player));
    }

    /** The retrieve to show for {@code holder}'s rope, while it is new. */
    @Nullable
    static ReelIn reelIn(LivingEntity holder) {
        Angler angler = ANGLERS.get(holder.getId());
        if (angler == null || angler.retrieveTick < 0L || !(holder instanceof Player player) || AnglerLink.fishing(player)) {
            return null;
        }
        long age = holder.level().getGameTime() - angler.retrieveTick;
        return age <= 2L ? new ReelIn(angler.retrieveTick, angler.retrieveFrom, angler.reelSpeed) : null;
    }

    /** Where the rope in {@code holder}'s hand ends now, in the world: a cast float leaves from there. */
    static void ropeEnd(LivingEntity holder, Vec3 end) {
        Angler angler = ANGLERS.get(holder.getId());
        if (angler != null) {
            angler.ropeEnd = end;
            angler.ropeEndNanos = System.nanoTime();
        }
    }

    /**
     * How far from the bobber's own position its float is drawn: for the first ticks of the flight it comes from where it left
     * the rope in the hand, so it never jumps from the hand to the eyes.
     */
    public static Vec3 carried(TackleEntity tackle, float partialTick) {
        float flown = TackleView.flown(tackle, partialTick);
        if (flown < 0.0F || tackle.winding()) {
            return Vec3.ZERO;
        }
        Player player = tackle.angler();
        Angler state = player == null ? null : ANGLERS.get(player.getId());
        if (state == null || state.ropeEnd == null || flown >= CARRY || System.nanoTime() - state.ropeEndNanos > 1_000_000_000L) {
            return Vec3.ZERO;
        }
        float share = 1.0F - smooth(Math.max(flown, 0.0F) / CARRY);
        return state.ropeEnd.subtract(tackle.getPosition(partialTick)).scale(share);
    }

    /** How far {@code holder}'s rod is bent now ({@link RodBend}): 0 straight, 1 at full load. */
    public static float bend(@Nullable LivingEntity holder, float partialTick) {
        Angler angler = holder == null ? null : ANGLERS.get(holder.getId());
        return angler == null ? 0.0F : Mth.lerp(partialTick, angler.bendOld, angler.bend);
    }

    /** The crank's turn now, in degrees about its axle. */
    public static float crank(@Nullable LivingEntity holder, float partialTick) {
        float scene = SceneMotion.crankFor(holder);
        if (!Float.isNaN(scene)) {
            return scene;
        }
        if (byHand(holder)) {
            return CrankHand.degrees();
        }
        Angler angler = holder == null ? null : ANGLERS.get(holder.getId());
        return angler == null ? 0.0F : Mth.lerp(partialTick, angler.crankOld, angler.crank);
    }

    /** Whether the local player's own hand turns the crank (VR): then it stands where that hand has it. */
    private static boolean byHand(@Nullable LivingEntity holder) {
        return CrankHand.turns() && holder == Minecraft.getInstance().player;
    }

    /** Whether the crank of {@code holder}'s reel is turning: then it is drawn apart from the rest of the rod. */
    static boolean crankTurning(@Nullable LivingEntity holder) {
        if (!Float.isNaN(SceneMotion.crankFor(holder)) || byHand(holder)) {
            return true;
        }
        Angler angler = holder == null ? null : ANGLERS.get(holder.getId());
        return angler != null && (angler.crank != angler.crankOld || Mth.wrapDegrees(angler.crank) != 0.0F);
    }

    /**
     * The rod in {@code player}'s hand during a cast, while its float is out and on a retrieve; null when it rests. While the float
     * is out the rod always has a pose of its own (at rest the same as vanilla's), so a held use repeating never plays vanilla's
     * re-equip dip on it.
     */
    @Nullable
    static HandPose pose(Player player, float partialTick) {
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle != null && tackle.state().fighting()) {
            return fight(player, tackle, partialTick);
        }
        if (tackle != null && (tackle.winding() || tackle.launchTick() >= 0)) {
            float wind = tackle.baseWindUp();
            float flown = TackleView.flown(tackle, partialTick);
            // On the rod the swing back plays and then holds, drawn back, while use is held; the forward stroke plays from the
            // moment the float leaves.
            float t = tackle.winding() || flown < 0.0F ? Math.min(tackle.tickCount + partialTick, wind) : wind + flown;
            HandPose cast = tackle.pole() ? swing(t, wind) : overhead(t, wind);
            if (cast != null || tackle.winding()) {
                return cast;
            }
        }
        if (tackle != null) {
            // Out on the water: held up a little while the line is reeled in, pulled toward a fish that takes.
            return fight(player, tackle, partialTick);
        }
        Angler angler = ANGLERS.get(player.getId());
        if (angler != null && angler.retrieveTick >= 0L) {
            float t = player.level().getGameTime() - angler.retrieveTick + partialTick;
            if (t < RETRIEVE) {
                float lift = Mth.sin(Mth.PI * t / RETRIEVE) * (1.0F - t / RETRIEVE * 0.5F);
                return new HandPose(lift * (angler.pole ? 20.0F : 10.0F), lift * 0.04F, 0.0F, 0.0F);
            }
        }
        return null;
    }

    /**
     * The rod playing a fish: the line's tension pulls the tip down toward it and turns it a little to its side, a line near
     * breaking makes it tremble; reeling holds it up (a pole is lifted high, that is how it brings the fish in), and the catch's
     * lift swings it up and back.
     */
    private static HandPose fight(Player player, TackleEntity bobber, float partialTick) {
        Angler angler = ANGLERS.get(player.getId());
        float reel = angler == null ? 0.0F : Mth.lerp(partialTick, angler.reelPoseOld, angler.reelPose);
        TackleView view = TackleView.of(bobber);
        float tension = view.tension(partialTick);
        float time = player.tickCount + partialTick;
        float kick = angler == null ? 0.0F : Mth.lerp(partialTick, angler.kickOld, angler.kick);
        float pitch = -FIGHT_PULL * tension + reel * (bobber.pole() ? POLE_LIFT_POSE : REEL_LIFT_POSE) + kick;
        float lift = -0.03F * tension + 0.03F * reel;
        float arm = 0.35F * tension - (bobber.pole() ? 0.6F : 0.3F) * reel;
        float roll = 0.0F;
        float sideYaw = 0.0F;
        if (angler != null) {
            // Leaning to the view's right is a roll the other way for a rod in the right hand (its roll leans in to the middle).
            float lean = Mth.lerp(partialTick, angler.leanOld, angler.lean);
            roll -= lean * SIDE_ROLL * rodArm(player);
            sideYaw = lean * SIDE_YAW;
        }
        if (tension > TREMBLE_FROM) {
            float strain = (tension - TREMBLE_FROM) / (1.0F - TREMBLE_FROM);
            if (bobber.tearing()) {
                strain *= TEARING_TREMBLE;
            }
            pitch += (Mth.sin(time * 2.9F) + 0.5F * Mth.sin(time * 5.3F)) * 1.6F * strain;
            arm += Mth.sin(time * 3.7F) * 0.04F * strain;
        }
        float shudder = 1.0F - view.shakeAge(bobber, partialTick) / SHUDDER_TICKS;
        if (bobber.state() == TackleState.FIGHT && shudder > 0.0F) {
            // The fish's head shake comes up the line: the rod shudders in the hand.
            pitch += Mth.sin(time * 4.3F) * SHUDDER * shudder;
            arm += Mth.sin(time * 3.1F) * 0.05F * shudder;
        }
        if (bobber.state() == TackleState.LIFT) {
            float u = smooth(Math.min(1.0F, (view.liftAge() + partialTick) / Catch.liftTicks(bobber.pole())));
            float swing = Mth.sin(Mth.PI * u);
            // The swing out of the water ends with the rod held up a little, the catch hanging from it to be looked at.
            pitch = Mth.lerp(u, pitch, SHOW_PITCH);
            arm = Mth.lerp(u, arm, SHOW_ARM);
            roll = SHOW_ROLL * u;
            pitch = Mth.lerp(swing, pitch, 30.0F);
            arm = Mth.lerp(swing, arm, -1.2F);
            lift += 0.05F * swing;
        }
        Vec3 toward = bobber.getPosition(partialTick).subtract(player.getPosition(partialTick));
        float side = Mth.wrapDegrees((float) (Mth.atan2(-toward.x, toward.z) * Mth.RAD_TO_DEG) - player.getViewYRot(partialTick));
        float yaw = Clamp.clamp(side * 0.35F, -MAX_FIGHT_YAW, MAX_FIGHT_YAW) * Math.min(1.0F, tension * 2.0F) + sideYaw;
        return new HandPose(pitch, lift, 0.0F, arm, yaw, roll);
    }

    /** 1 when the rod is in the right arm, -1 in the left. */
    private static int rodArm(Player player) {
        boolean main = player.getMainHandItem().getItem() instanceof FishingRodItem;
        return (player.getMainArm() == HumanoidArm.RIGHT) == main ? 1 : -1;
    }

    /** How far {@code player}'s rod leans to the right of the view for a run across, -1 to 1 (the angler's camera follows it). */
    static float sideLean(Player player, float partialTick) {
        Angler angler = ANGLERS.get(player.getId());
        return angler == null ? 0.0F : Mth.lerp(partialTick, angler.leanOld, angler.lean);
    }

    /** A pole's swing: lifted back a little, then forward and down past the release, then home. */
    @Nullable
    private static HandPose swing(float t, float wind) {
        if (t < wind) {
            float u = smooth(t / wind);
            return new HandPose(22.0F * u, 0.05F * u, 0.0F, -0.9F * u);
        }
        float forward = 3.0F;
        if (t < wind + forward) {
            float u = (t - wind) / forward;
            u *= u;
            return new HandPose(Mth.lerp(u, 22.0F, -28.0F), Mth.lerp(u, 0.05F, -0.03F), 0.0F, Mth.lerp(u, -0.9F, 0.3F));
        }
        float settle = (t - wind - forward) / (POLE_FOLLOW - forward);
        if (settle >= 1.0F) {
            return null;
        }
        float u = smooth(settle);
        return new HandPose(Mth.lerp(u, -28.0F, 0.0F), Mth.lerp(u, -0.03F, 0.0F), 0.0F, Mth.lerp(u, 0.3F, 0.0F));
    }

    /** A reel's overhead cast: back over the shoulder, a quick whip forward, follow through, home. */
    @Nullable
    private static HandPose overhead(float t, float wind) {
        if (t < wind) {
            float u = 1.0F - (1.0F - t / wind) * (1.0F - t / wind) * (1.0F - t / wind);
            return new HandPose(REEL_BACK * u, 0.04F * u, 0.0F, REEL_ARM * u);
        }
        float whip = 2.0F;
        if (t < wind + whip) {
            float u = (t - wind) / whip;
            u *= u;
            return new HandPose(Mth.lerp(u, REEL_BACK, -26.0F), Mth.lerp(u, 0.04F, -0.02F), Mth.lerp(u, 0.0F, -0.05F), Mth.lerp(u, REEL_ARM, 0.35F));
        }
        float settle = (t - wind - whip) / (REEL_FOLLOW - whip);
        if (settle >= 1.0F) {
            return null;
        }
        float u = smooth(settle);
        return new HandPose(Mth.lerp(u, -26.0F, 0.0F), Mth.lerp(u, -0.02F, 0.0F), Mth.lerp(u, -0.05F, 0.0F), Mth.lerp(u, 0.35F, 0.0F));
    }

    private static float smooth(float t) {
        float u = Clamp.clamp(t, 0.0F, 1.0F);
        return u * u * (3.0F - 2.0F * u);
    }

    /**
     * The cast line from the float ({@code from}) to the rod's tip ({@code to}), in the bobber renderer's pixels. A reel lets out
     * what it needs and the line hangs as vanilla's, lowest near the float; a pole's line is as long as it is, and so is every line in a
     * tracked hand: it sags by its slack and pulls straight at full length.
     */
    public static Vector3f[] castLine(TackleEntity bobber, Vector3f from, Vector3f to, int steps) {
        Vector3f span = new Vector3f(to).sub(from);
        Vector3f[] points = new Vector3f[steps + 1];
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        TackleView view = TackleView.of(bobber);
        float taut = view.tension(partialTick);
        float hum = taut > HUM_FROM ? (taut - HUM_FROM) / (1.0F - HUM_FROM) * HUM
                * Mth.sin((bobber.tickCount + partialTick) * 3.7F) : 0.0F;
        if (bobber.state() == TackleState.LIFT) {
            // The catch hangs from the tip: its weight pulls the line straight.
            taut = 1.0F;
        }
        if (bobber.pole() || bobber.handLine() > 0.0F && !bobber.state().fighting()) {
            float chord = span.length();
            float line = bobber.handLine() > 0.0F ? bobber.handLine() * 16.0F - HAND_TIES : (float) (bobber.flight() == null ? Cast.POLE_LINE : bobber.flight().launch().line()) * 16.0F + 4.0F;
            float slack = Math.max(0.0F, line - chord);
            // A hanging line's depth for its slack, by the parabola's arc length: L = d + 8 s^2 / (3 d).
            float sag = Math.min((float) Math.sqrt(3.0F * chord * slack / 8.0F), chord * MAX_SAG);
            // Slack beyond that lies on the ground or the water by the float: the line never dips under the float.
            sag = Math.min(sag, Math.max(0.0F, (to.y - from.y) * 0.5F) + 1.0F);
            // A fish on the line pulls it straight.
            sag *= 1.0F - taut;
            for (int i = 0; i <= steps; i++) {
                float t = (float) i / steps;
                points[i] = new Vector3f(span).mul(t).add(from).sub(0.0F, 4.0F * sag * t * (1.0F - t) - hum * Mth.sin(Mth.PI * t), 0.0F);
            }
            return points;
        }
        // A slack line on the water lies along it from the float before it rises to the tip; the reel and a fish draw it up.
        float lie = 0.0F;
        if (bobber.onWater() && !bobber.state().fighting()) {
            lie = LIE_SHARE * view.slack() * (1.0F - taut);
        }
        Vector3f water = new Vector3f(span.x * lie, -LIE_DROP, span.z * lie).add(from);
        Vector3f rest = new Vector3f(to).sub(water);
        for (int i = 0; i <= steps; i++) {
            float t = (float) i / steps;
            if (lie > 0.0F && t <= lie) {
                // On the water: the first point is the float's tie, the rest lie on the surface.
                points[i] = i == 0 ? new Vector3f(from) : new Vector3f(span.x * t, -LIE_DROP, span.z * t).add(from);
                continue;
            }
            float u = lie > 0.0F ? (t - lie) / (1.0F - lie) : t;
            Vector3f base = lie > 0.0F ? water : from;
            Vector3f arc = lie > 0.0F ? rest : span;
            // Vanilla's hanging line, drawn straight as the line tightens.
            float rise = Mth.lerp(taut, (u * u + u) * 0.5F, u);
            points[i] = new Vector3f(arc.x * u, arc.y * rise + hum * Mth.sin(Mth.PI * u), arc.z * u).add(base);
        }
        return points;
    }
}
