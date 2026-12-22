package com.pockyl.handson_fishing.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.HandUse;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.WorldHead;
import com.pockyl.handson_fishing.Config;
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
 * Tracked hands (VR) at work with the rod: the finger of its hand on the line, let go in the swing that casts, the lift that strikes
 * and hoists, the free hand on the crank, a pole raised to pull, the rod swept against a running fish. What the motions mean is
 * told by the recognisers of {@code hands}, what comes of them is the server's ({@link HandsNetwork}). The use button holds the
 * line for a cast as the finger does; with the line out it works as on a flat screen, and is all there is on a server without
 * that channel.
 */
public final class RodHandling implements HandUse {
    private static final RodHandling INSTANCE = new RodHandling();
    /** Ticks a pole is held up before that takes its empty line in: a strike that missed goes as high, but does not stay there. */
    private static final int HELD_UP = 10;
    /** A cast let go this well in time is felt and heard as a good one; under the other as a poor one. */
    private static final float GOOD = 0.97F;
    private static final float POOR = 0.75F;
    /** Ticks after the line was let go in which a swing may still take it along, and how often a session is told how to cast. */
    private static final int MAY_FLY = 18;
    private static final int TELLS = 3;
    /** The server forgets the hands after five ticks without a word. */
    private static final int TELL_EVERY = 4;

    private final SwingCast swing = new SwingCast();
    private final LiftStrike lift = new LiftStrike();
    private final RodSweep sweep = new RodSweep();
    /** The hand whose finger has the line, the rod's; null when none has. */
    @Nullable
    private InteractionHand finger;
    private long lastPose;
    /** The use button holds the line; or it went down while there was no line to hold, and has to be let go first. */
    private boolean button;
    private boolean spent;
    /** Ticks left for a line let go to fly; whether it was held a tick ago; how often its angler was told how to cast. */
    private int mayFly;
    private boolean held;
    private int tells;
    /** Casts made by hand since the game started: who can cast is told no more. */
    private int casts;
    /** Ticks a pole with nothing on its line has been held up. */
    private int heldUp;
    /** The server was told of hands at work and is to hear when they stop. */
    private boolean told;
    private float toldShare;
    private float toldHeading;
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
        return player != null && hand == AnglerLink.rodHand(player) && (hand == finger || AnglerLink.fishing(player));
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
            if (!AnglerLink.fishing(player)) {
                finger = rodHand;
                RodFeel.feel(rodHand, HandFeel.TICK, 1.0F);
            }
            return;
        }
        if (HandCatch.reaches(player, hand)) {
            // Said first that a hand takes it: the lift may be a tick old, and the server gives it to none it has not heard of.
            HandsLink.send(new HandsNetwork.HandWork(toldHeading, 0.0F, true));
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
        if (hand == finger) {
            finger = null;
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

    private void tick(@Nullable LocalPlayer player) {
        boolean down = Minecraft.getInstance().options.keyUse.isDown();
        button &= down;
        spent &= down;
        InteractionHand rodHand = player == null || !WorldHands.isTracking() ? null : AnglerLink.rodHand(player);
        WorldHand hand = rodHand == null ? null : WorldHands.hand(rodHand).orElse(null);
        WorldHead head = hand == null ? null : WorldHands.head().orElse(null);
        if (head == null) {
            rest();
            return;
        }
        HeldRod.Moment moment = HeldRod.moment(player, rodHand, hand.position());
        double seconds = Math.max(0.0D, (moment.nanos() - lastPose) / 1.0E9D);
        lastPose = moment.nanos();
        float scale = WorldHands.scale();
        Vec3 palm = hand.position().subtract(moment.feet()).scale(1.0D / scale);
        Vec3 eyes = head.position().subtract(moment.feet()).scale(1.0D / scale);
        Vec3 rod = RodGrip.way(hand.rotation(), Config.vrRodAngle());
        boolean link = HandsLink.available();
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null && building(player, rodHand)) {
            rest();
            return;
        }
        if (tackle != null) {
            spent |= down && !button;
        }
        if (tackle == null || tackle.winding()) {
            lift.reset();
            sweep.reset();
            CrankHand.letGo();
            told = false;
            if (!link || RodData.missing(player.getItemInHand(rodHand)) != null) {
                swing.reset();
                return;
            }
            swing.ease(Config.vrCastEase());
            boolean holds = finger == rodHand || button;
            SwingCast.Cast cast = swing.tick(palm, rod, eyes, head.forward(), holds, seconds);
            if (cast != null) {
                cast(player, rodHand, cast);
                mayFly = 0;
                casts++;
            } else if (held && !holds) {
                mayFly = MAY_FLY;
            } else if (holds) {
                mayFly = 0;
            } else if (mayFly > 0 && --mayFly == 0 && casts == 0 && tells < TELLS && Config.hints()) {
                // Let go without a swing, as a button is clicked: that casts nothing, and nothing else says why.
                tells++;
                player.displayClientMessage(Component.translatable("hint.handson_fishing.cast.vr"), true);
            }
            held = holds;
            return;
        }
        swing.reset();
        held = false;
        mayFly = 0;
        out(player, tackle, rodHand, hand, palm, rod, eyes, head.forward(), seconds);
    }

    /** The line is out. */
    private void out(LocalPlayer player, TackleEntity tackle, InteractionHand rodHand, WorldHand hand, Vec3 palm, Vec3 rod, Vec3 eyes, Vec3 look,
            double seconds) {
        lift.ease(Config.vrStrikeEase());
        boolean fight = tackle.state() == TackleState.FIGHT;
        if (lift.tick(palm, rod, eyes, look, seconds) && (tackle.state().biting() || fight && tackle.surfaced())) {
            HandsLink.send(new HandsNetwork.Lift());
        }
        HeldRod held = HeldRod.of(player);
        float share = 0.0F;
        if (tackle.pole()) {
            boolean up = !fight && !tackle.state().biting() && RodGrip.raised(rod) >= RodGrip.TAKES_IN;
            heldUp = up ? heldUp + 1 : 0;
            share = fight ? RodGrip.polePull(rod) : heldUp > HELD_UP ? 1.0F : 0.0F;
        } else if (held != null && cranks(tackle)) {
            share = CrankHand.tick(held, hand, WorldHands.hand(free(rodHand)).orElse(null), seconds);
        } else {
            CrankHand.letGo();
        }
        float heading = sweep.tick(rod, look);
        tell(share, heading, fight || tackle.state() == TackleState.LIFT, HandCatch.waitsFor(player, tackle));
    }

    /**
     * Tells the server how the hands work the line: once a tick at most, only while something changes, and often enough that it does
     * not forget them. In a fight and with the catch out of the water ({@code always}) it hears of them all the time: the rod held
     * still is something to know, or the head's turning would count for the rod's.
     */
    private void tell(float share, float heading, boolean always, boolean takes) {
        sinceTold++;
        boolean works = share > 0.0F || always;
        if (!works && !told) {
            return;
        }
        boolean changed = Math.abs(share - toldShare) > 0.02F || always && Math.abs(Mth.wrapDegrees(heading - toldHeading)) > 0.5F;
        if (told && works && !changed && sinceTold < TELL_EVERY) {
            return;
        }
        HandsLink.send(new HandsNetwork.HandWork(heading, share, takes));
        told = works;
        toldShare = share;
        toldHeading = heading;
        sinceTold = 0;
    }

    private static InteractionHand free(InteractionHand rodHand) {
        return rodHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    private void rest() {
        swing.reset();
        lift.reset();
        sweep.reset();
        finger = null;
        button = false;
        spent = Minecraft.getInstance().options.keyUse.isDown();
        told = false;
        CrankHand.letGo();
    }

    private static void cast(LocalPlayer player, InteractionHand rodHand, SwingCast.Cast cast) {
        HeldRod rod = HeldRod.of(player);
        // Without a tip the line leaves as from the eyes: no server takes one so far off.
        Vec3 start = rod == null ? new Vec3(0.0D, -1000.0D, 0.0D) : rod.tip().subtract(player.getEyePosition());
        HandsLink.send(new HandsNetwork.Cast(cast.yaw(), cast.pitch(), cast.strength(), start));
        if (cast.timing() >= GOOD) {
            // Let go just in time: the line runs off with a song.
            RodFeel.feel(rodHand, HandFeel.POP, 1.0F);
            Vec3 at = rod == null ? player.position() : rod.tip();
            player.level().playLocalSound(at.x, at.y, at.z, FishingSounds.SING.get(), SoundSource.PLAYERS, 1.0F, 1.2F, false);
        } else {
            RodFeel.feel(rodHand, cast.timing() >= POOR ? HandFeel.TICK : HandFeel.SOFT, 1.0F);
        }
    }

    /**
     * The use button was pressed with {@code hand}'s stack: whether that is the line held for a cast and nothing the game is to hear of.
     * With tracked hands the button throws nothing by itself, only a swing does ({@link SwingCast}).
     */
    public static boolean holdsLine(Player player, InteractionHand hand) {
        return INSTANCE.holds(player, hand);
    }

    private boolean holds(Player player, InteractionHand hand) {
        if (player != Minecraft.getInstance().player || !WorldHands.isTracking() || !HandsLink.available() || AnglerLink.rodHand(player) != hand
                || AnglerLink.fishing(player) || building(player, hand) || RodData.missing(player.getItemInHand(hand)) != null) {
            return false;
        }
        if (!button && !spent) {
            button = true;
            RodFeel.feel(hand, HandFeel.TICK, 1.0F);
        }
        return true;
    }

    /** The button that holds the line is down: it uses nothing else that comes before the eyes as the rod swings. */
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isUseItem() && INSTANCE.button) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }
}
