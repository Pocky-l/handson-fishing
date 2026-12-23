package com.pockyl.handson_fishing.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.HandUse;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.WorldHead;
import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.journal.VrJournal;
import com.pockyl.handson_fishing.hands.HandsNetwork;
import com.pockyl.handson_fishing.hands.LiftStrike;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.hands.RodSweep;
import com.pockyl.handson_fishing.hands.SwingCast;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.registry.FishingSounds;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

/**
 * Tracked hands (VR) at work with the rod: the finger on its trigger, opened in the swing that casts, the lift that strikes and
 * hoists, the free hand on the crank, the rod's tip that drags the line and all that hangs on it, the rod swept against a running
 * fish. What the motions mean is told by the recognisers of {@code hands}, what comes of them is the server's ({@link HandsNetwork}).
 * The trigger is the only button there is, and only for the cast: the use button works no line that hands hold, in or out. A server
 * without that channel is fished on by the buttons.
 */
public final class RodHandling implements HandUse {
    private static final RodHandling INSTANCE = new RodHandling();
    /** A cast this hard is felt and heard as a good one; under the other as a poor one. */
    private static final float GOOD = 1.0F;
    private static final float POOR = 0.7F;
    /** How often a session is told how to cast. */
    private static final int TELLS = 3;
    /** Seconds a pose may stay the same before it is one of a hand at rest: a stand-in's hands move by the tick. */
    private static final double STILL = 0.06D;
    /** Blocks the tip has to move to be told again at once. */
    private static final double TIP_MOVED = 0.02D;
    /** The server forgets the hands after five ticks without a word. */
    private static final int TELL_EVERY = 4;
    private static final Vec3 NOWHERE = new Vec3(0.0D, -1000.0D, 0.0D);

    private final SwingCast swing = new SwingCast();
    private final LiftStrike lift = new LiftStrike();
    private final RodSweep sweep = new RodSweep();
    /** The finger is on the line. */
    private boolean finger;
    /** The trigger went down while there was no line to hold, and has to be let go first. */
    private boolean spent = true;
    /** The pose the swing was last fed with, and when (nanoseconds). */
    private Vec3 fedPalm = Vec3.ZERO;
    private Vec3 fedRod = Vec3.ZERO;
    private long fedAt;
    private long lastPose;
    /** The finger let go, and what came of it is to be seen; how often its angler was told how to cast. */
    private boolean letGo;
    private int tells;
    /** Casts made by hand since the game started: who can cast is told no more. */
    private int casts;
    /** The server was told of hands at work and is to hear when they stop. */
    private boolean told;
    private float toldShare;
    private float toldHeading;
    private Vec3 toldTip = Vec3.ZERO;
    private int sinceTold;

    private RodHandling() {
    }

    public static RodHandling get() {
        return INSTANCE;
    }

    @Override
    public boolean wants(WorldHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        InteractionHand rodHand = player == null ? null : AnglerLink.rodHand(player);
        if (rodHand == null) {
            return false;
        }
        if (building(player, rodHand)) {
            // The free hand is the scene's; the rod's is not to hit with the rod by closing on it.
            return hand.hand() == rodHand;
        }
        if (!HandsLink.available()) {
            return false;
        }
        if (hand.hand() == rodHand) {
            // The line out, the finger has nothing to hold, but a hand closing on its rod is not to hit with it.
            return AnglerLink.fishing(player) || RodData.missing(player.getItemInHand(rodHand)) == null;
        }
        if (HandCatch.reaches(player, hand)) {
            return true;
        }
        HeldRod rod = HeldRod.of(player);
        return rod != null && cranks(AnglerLink.of(player)) && CrankHand.reaches(rod, hand);
    }

    @Override
    public boolean takesHand(InteractionHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && hand == AnglerLink.rodHand(player) && (finger || AnglerLink.fishing(player));
    }

    @Override
    public boolean stillsSwing(InteractionHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && (player.getItemInHand(hand).getItem() instanceof RodItem || CrankHand.isHeldBy(hand) || HandCatch.isHeldBy(hand));
    }

    @Override
    public void press(WorldHand hand) {
        LocalPlayer player = Minecraft.getInstance().player;
        InteractionHand rodHand = player == null ? null : AnglerLink.rodHand(player);
        if (rodHand == null || building(player, rodHand)) {
            return;
        }
        if (hand.hand() == rodHand) {
            // Its trigger is read each frame ({@link #frame}); its grip only holds the rod.
            return;
        }
        if (HandCatch.reaches(player, hand)) {
            // Said first that a hand takes it: the lift may be a tick old, and the server gives it to none it has not heard of.
            HandsLink.send(new HandsNetwork.HandWork(toldHeading, 0.0F, true, toldTip));
            HandCatch.take(player, hand.hand());
            return;
        }
        HeldRod rod = HeldRod.of(player);
        WorldHand holding = WorldHands.hand(rodHand).orElse(null);
        if (rod != null && holding != null && cranks(AnglerLink.of(player))) {
            CrankHand.grip(rod, holding, hand);
        }
    }

    @Override
    public void release(InteractionHand hand) {
        if (HandCatch.isHeldBy(hand)) {
            HandCatch.open(hand);
        }
    }

    /** Whether the rod in that hand is being built there: then no line leaves it and the crank wants nothing. */
    private static boolean building(Player player, InteractionHand rodHand) {
        return DiegesisClient.heldStation(player.getItemInHand(rodHand)).isPresent();
    }

    /** Whether the crank has work now: a line out on a reel, until the catch is out of the water. */
    private static boolean cranks(@Nullable TackleEntity tackle) {
        return tackle != null && !tackle.pole() && !tackle.winding() && tackle.state() != TackleState.LIFT;
    }

    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) {
            INSTANCE.tick(Minecraft.getInstance().player);
            HandCatch.tick(Minecraft.getInstance().player);
        }
    }

    /** The rod's hand and the head as one moment has them, in metres of the player from their feet. */
    private record Pose(WorldHand hand, Vec3 palm, Vec3 rod, Vec3 eyes, Vec3 look) {
        @Nullable
        static Pose of(InteractionHand rodHand, @Nullable Vec3 feet) {
            WorldHand hand = WorldHands.hand(rodHand).orElse(null);
            WorldHead head = hand == null || feet == null ? null : WorldHands.head().orElse(null);
            if (head == null) {
                return null;
            }
            float scale = 1.0F / WorldHands.scale();
            return new Pose(hand, hand.position().subtract(feet).scale(scale), RodGrip.way(hand.rotation(), Config.vrRodAngle()),
                    head.position().subtract(feet).scale(scale), head.forward());
        }
    }

    /**
     * Once a frame, at {@code now} (nanoseconds) with the player's feet at {@code feet}: the finger and the swing. Not by the tick, in which
     * a swung rod turns thirty degrees and an opened finger is seen late.
     */
    void frame(LocalPlayer player, long now, Vec3 feet) {
        InteractionHand rodHand = AnglerLink.rodHand(player);
        TackleEntity tackle = AnglerLink.of(player);
        if (rodHand == null || !HandsLink.available() || tackle != null || building(player, rodHand)
                || RodData.missing(player.getItemInHand(rodHand)) != null) {
            noCast();
            return;
        }
        Pose pose = Pose.of(rodHand, feet);
        if (pose == null) {
            noCast();
            return;
        }
        boolean down = WorldHands.isTriggerDown(rodHand);
        // Closed while it points at the open journal, it is that book's trigger.
        spent |= down && !finger && VrJournal.hasTrigger(rodHand);
        spent &= down;
        boolean held = down && !spent;
        if (held && !finger) {
            RodFeel.feel(rodHand, HandFeel.TICK, 1.0F);
        }
        letGo |= finger && !held;
        double seconds = Math.max(0.0D, (now - fedAt) / 1.0E9D);
        if (held == finger && seconds < STILL && pose.palm.equals(fedPalm) && pose.rod.equals(fedRod)) {
            // No new pose yet.
            return;
        }
        finger = held;
        fedAt = now;
        fedPalm = pose.palm;
        fedRod = pose.rod;
        swing.ease(Config.vrCastEase());
        SwingCast.Cast cast = swing.tick(pose.palm, pose.rod, pose.eyes, pose.look, held, seconds);
        if (cast != null) {
            cast(player, rodHand, cast);
            casts++;
        }
        if (letGo && !swing.waits()) {
            letGo = false;
            if (Config.vrCastLog()) {
                HandsOnFishing.LOGGER.info("Cast by hand: {}", swing.said());
            }
            if (cast == null && casts == 0 && tells < TELLS && Config.hints()) {
                // Let go without a swing, as a button is clicked: that casts nothing, and nothing else says why.
                tells++;
                player.displayClientMessage(Component.translatable("hint.handson_fishing.cast.vr"), true);
            }
        }
    }

    /** No line to hold now: a trigger that is down has to be let go before it holds the next. */
    private void noCast() {
        swing.reset();
        finger = false;
        letGo = false;
        spent = true;
    }

    private void tick(@Nullable LocalPlayer player) {
        InteractionHand rodHand = player == null || !WorldHands.isTracking() ? null : AnglerLink.rodHand(player);
        TackleEntity tackle = rodHand == null ? null : AnglerLink.of(player);
        if (rodHand == null) {
            noCast();
        }
        WorldHand hand = tackle == null || tackle.winding() ? null : WorldHands.hand(rodHand).orElse(null);
        HeldRod.Moment moment = hand == null ? null : HeldRod.moment(player, rodHand, hand.position());
        Pose pose = moment == null ? null : Pose.of(rodHand, moment.feet());
        if (pose == null) {
            lift.reset();
            sweep.reset();
            CrankHand.letGo();
            told = false;
            return;
        }
        double seconds = Math.max(0.0D, (moment.nanos() - lastPose) / 1.0E9D);
        lastPose = moment.nanos();
        out(player, tackle, rodHand, pose, moment.feet().add(0.0D, player.getEyeHeight(), 0.0D), seconds);
    }

    /** The line is out. */
    private void out(LocalPlayer player, TackleEntity tackle, InteractionHand rodHand, Pose pose, Vec3 eyes, double seconds) {
        lift.ease(Config.vrStrikeEase());
        boolean fight = tackle.state() == TackleState.FIGHT;
        if (lift.tick(pose.palm, pose.rod, pose.eyes, pose.look, seconds) && (tackle.state().biting() || fight && tackle.surfaced())) {
            HandsLink.send(new HandsNetwork.Lift());
        }
        HeldRod held = HeldRod.of(player);
        float share = 0.0F;
        if (held != null && cranks(tackle)) {
            share = CrankHand.tick(held, pose.hand, WorldHands.hand(free(rodHand)).orElse(null), seconds);
        } else {
            CrankHand.letGo();
        }
        float heading = sweep.tick(pose.rod, pose.look);
        // Without a tip the server takes the line as a mouse's: it accepts none so far off.
        Vec3 tip = held == null ? NOWHERE : held.straightTip().subtract(eyes);
        tell(share, heading, HandCatch.waitsFor(player, tackle), tip);
    }

    /**
     * Tells the server how the hands work the line: once a tick at most, only what has changed, and often enough that it does not forget
     * them: as long as it hears of hands the line is theirs, and no button's.
     */
    private void tell(float share, float heading, boolean takes, Vec3 tip) {
        sinceTold++;
        boolean changed = Math.abs(share - toldShare) > 0.02F || Math.abs(Mth.wrapDegrees(heading - toldHeading)) > 0.5F
                || tip.distanceToSqr(toldTip) > TIP_MOVED * TIP_MOVED;
        if (told && !changed && sinceTold < TELL_EVERY) {
            return;
        }
        HandsLink.send(new HandsNetwork.HandWork(heading, share, takes, tip));
        told = true;
        toldShare = share;
        toldHeading = heading;
        toldTip = tip;
        sinceTold = 0;
    }

    private static InteractionHand free(InteractionHand rodHand) {
        return rodHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    private static void cast(LocalPlayer player, InteractionHand rodHand, SwingCast.Cast cast) {
        HeldRod rod = HeldRod.of(player);
        // Without a tip the line leaves as from the eyes: no server takes one so far off.
        Vec3 start = rod == null ? NOWHERE : rod.tip().subtract(player.getEyePosition());
        HandsLink.send(new HandsNetwork.Cast(cast.yaw(), cast.pitch(), cast.strength(), start));
        if (cast.strength() >= GOOD) {
            // Let go in the fast of the swing: the line runs off with a song.
            RodFeel.feel(rodHand, HandFeel.POP, 1.0F);
            Vec3 at = rod == null ? player.position() : rod.tip();
            player.level().playLocalSound(at.x, at.y, at.z, FishingSounds.SING.get(), SoundSource.PLAYERS, 1.0F, 1.2F, false);
        } else {
            RodFeel.feel(rodHand, cast.strength() >= POOR ? HandFeel.TICK : HandFeel.SOFT, 1.0F);
        }
    }

    /** Whether the local player's hands work the line: tracked, a rod in one of them, and a server that hears them. */
    public static boolean works() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && WorldHands.isTracking() && AnglerLink.rodHand(player) != null && HandsLink.available();
    }

    /**
     * The use button was pressed with {@code hand}'s stack: whether that is a rod the hands work, and nothing the game is to hear of. A rod
     * that lacks a part says so by its use, one being built has its scene.
     */
    public static boolean takesUse(Player player, InteractionHand hand) {
        return player == Minecraft.getInstance().player && works() && AnglerLink.rodHand(player) == hand && !building(player, hand)
                && (AnglerLink.fishing(player) || RodData.missing(player.getItemInHand(hand)) == null);
    }
}
