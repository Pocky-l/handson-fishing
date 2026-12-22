package com.pockyl.handson_fishing.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import com.pockyl.handson_fishing.hands.HandsNetwork;
import com.pockyl.handson_fishing.hands.LiftStrike;
import com.pockyl.handson_fishing.hands.RodBench;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.hands.RodSweep;
import com.pockyl.handson_fishing.hands.SwingCast;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

/**
 * Tracked hands (VR) at work with the rod: the finger of its hand on the line and the swing that casts, the lift that strikes, the
 * free hand on the crank, a pole raised to pull, the rod swept against a running fish. What the motions mean is told by the
 * recognisers of {@code hands}, what comes of them is the server's ({@link HandsNetwork}). The use button does all of it as on a flat
 * screen, and is all there is on a server without that channel.
 */
public final class RodHandling implements HandUse {
    private static final RodHandling INSTANCE = new RodHandling();
    /** Metres from the crank at which the hand on it has left it. */
    private static final double LEAVES = 0.55D;
    /** Ticks a use let go waits for the swing it may belong to: the hand opens before the fastest moment, or while it swings. */
    private static final int WAITS = 4;
    private static final int WAITS_SWINGING = 8;
    /** A cast by the button goes at most this far (degrees) over or under the level. */
    private static final float BUTTON_PITCH = 15.0F;
    /** A hand pointing up or down more steeply than this (its level part) has no heading: the head's is taken. */
    private static final double LEVEL = 0.35D;
    /** Ticks after a line came in or the crank was let go in which the free hand shut at the rod builds nothing: it was reeling. */
    private static final int BUILDS_AFTER = 20;
    /** Ticks the free hand is shut at the rod before the scene opens: when the rod's hand shuts within them, both hold it for a cast. */
    private static final int BOTH_HANDS = 4;
    /** The server forgets the hands after five ticks without a word. */
    private static final int TELL_EVERY = 4;

    private final SwingCast swing = new SwingCast();
    private final LiftStrike lift = new LiftStrike();
    private final RodSweep sweep = new RodSweep();
    /** The hand whose finger has the line, the rod's; null when none has. */
    @Nullable
    private InteractionHand finger;
    /** Ticks left in which the free hand opens no scene ({@link #BUILDS_AFTER}). */
    private int reeled;
    /** The free hand shut at the rod to build it, and the ticks it has been. */
    @Nullable
    private InteractionHand builder;
    private int builderFor;
    private long lastPose;
    /** A cast by a swing went out while the use button was down: letting go of it casts nothing more. */
    private boolean flew;
    /** Ticks since the use button was let go with the line on the rod, 0 while it is down. */
    private int letGo;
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
        if (hand.hand() != rodHand && opens(player, rodHand, hand)) {
            return true;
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
        if (hand.hand() != rodHand && opens(player, rodHand, hand)) {
            builder = hand.hand();
            builderFor = 0;
            RodFeel.feel(builder, HandFeel.TICK, 1.0F);
            return;
        }
        if (hand.hand() == rodHand) {
            if (!AnglerLink.fishing(player)) {
                finger = rodHand;
                // Both hands shut on the rod: a cast, not the scene.
                builder = null;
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
            CrankHand.take(rod, holding, hand);
        }
    }

    @Override
    public void hold(WorldHand hand) {
        if (hand.hand() == builder && ++builderFor >= BOTH_HANDS) {
            build();
        }
    }

    @Override
    public void release(InteractionHand hand) {
        if (hand == builder && WorldHands.hand(hand).isPresent()) {
            // Shut and opened again at once: meant all the same.
            build();
        }
        if (HandCatch.isHeldBy(hand)) {
            HandCatch.open(hand);
        } else if (CrankHand.isHeldBy(hand)) {
            CrankHand.letGo();
        }
        if (hand == finger) {
            finger = null;
        }
    }

    /** The free hand took the rod up to build it: its scene opens, if nothing came of the rod meanwhile. */
    private void build() {
        InteractionHand hand = builder;
        builder = null;
        LocalPlayer player = Minecraft.getInstance().player;
        InteractionHand rodHand = player == null ? null : AnglerLink.rodHand(player);
        if (rodHand == null || rodHand == hand || !idle(player) || !DiegesisClient.openHeldByGesture(rodHand)) {
            return;
        }
        rest();
        RodFeel.feel(hand, HandFeel.POP, 1.0F);
        RodFeel.feel(rodHand, HandFeel.TICK, 1.0F);
    }

    /** Whether the rod in that hand is being built there: then no line leaves it and the crank wants nothing. */
    private static boolean building(Player player, InteractionHand rodHand) {
        return DiegesisClient.heldStation(player.getItemInHand(rodHand)).isPresent();
    }

    /**
     * Whether the free hand shut here takes the rod up to build it: at the handle, the reel or the blank near them, the line in, and
     * no cast under way, for which the other hand may help to hold it. Not right after the line came in: that hand was at the crank.
     */
    private boolean opens(Player player, InteractionHand rodHand, WorldHand hand) {
        HeldRod rod = HeldRod.in(rodHand);
        return rod != null && reeled == 0 && idle(player) && player.getItemInHand(rodHand).getItem() instanceof RodItem
                && RodBench.atRod(rod.pixels(hand.position()), rod.reel() != null, rod.metre());
    }

    /** Whether nothing is under way with the rod: no line out, none held for a cast. */
    private boolean idle(Player player) {
        return finger == null && !player.isUsingItem() && !AnglerLink.fishing(player);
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
        reeled = AnglerLink.fishing(player) || CrankHand.isHeld() ? BUILDS_AFTER : Math.max(0, reeled - 1);
        if (player == null || !player.isUsingItem()) {
            flew = false;
            letGo = 0;
        } else if (Minecraft.getInstance().options.keyUse.isDown()) {
            // Pressed again before the line was gone.
            letGo = 0;
        }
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
            SwingCast.Cast cast = swing.tick(palm, rod, eyes, head.forward(), finger == rodHand || usesRod(player) && letGo == 0, seconds);
            if (cast != null) {
                flew = usesRod(player);
                cast(player, cast.yaw(), cast.pitch(), cast.strength());
            }
            return;
        }
        swing.reset();
        out(player, tackle, rodHand, hand, palm, rod, eyes, head.forward(), seconds);
    }

    /** The line is out. */
    private void out(LocalPlayer player, TackleEntity tackle, InteractionHand rodHand, WorldHand hand, Vec3 palm, Vec3 rod, Vec3 eyes, Vec3 look,
            double seconds) {
        lift.ease(Config.vrStrikeEase());
        if (lift.tick(palm, rod, eyes, look, seconds) && tackle.state().biting()) {
            HandsLink.send(new HandsNetwork.Lift());
        }
        HeldRod held = HeldRod.of(player);
        float share = 0.0F;
        if (CrankHand.isHeld()) {
            if (held == null || !cranks(tackle) || !CrankHand.near(held, hand, LEAVES)) {
                CrankHand.letGo();
            } else {
                share = CrankHand.tick(held, hand, seconds);
            }
        }
        boolean fight = tackle.state() == TackleState.FIGHT;
        if (fight && tackle.pole()) {
            share = RodGrip.polePull(rod);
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

    private void rest() {
        swing.reset();
        lift.reset();
        sweep.reset();
        finger = null;
        builder = null;
        told = false;
        CrankHand.letGo();
    }

    private static boolean usesRod(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof RodItem;
    }

    private static void cast(LocalPlayer player, float yaw, float pitch, float strength) {
        HeldRod rod = HeldRod.of(player);
        // Without a tip the line leaves as from the eyes: no server takes one so far off.
        Vec3 start = rod == null ? new Vec3(0.0D, -1000.0D, 0.0D) : rod.tip().subtract(player.getEyePosition());
        HandsLink.send(new HandsNetwork.Cast(yaw, pitch, strength, start));
    }

    /**
     * The use button was let go: whether the game is to keep that to itself this tick. With tracked hands the line does not leave by
     * the look: a swing under way takes it along ({@link SwingCast}), and without one it flies where the hand points, by how long
     * the button was held. The server hears of the cast before it hears of the button, and so casts by it.
     */
    public static boolean keepsRelease(Player player) {
        return INSTANCE.keeps(player);
    }

    private boolean keeps(Player player) {
        if (!(player instanceof LocalPlayer angler) || !usesRod(player) || !WorldHands.isTracking() || !HandsLink.available()) {
            return false;
        }
        TackleEntity tackle = AnglerLink.of(player);
        WorldHand hand = WorldHands.hand(player.getUsedItemHand()).orElse(null);
        if (flew || hand == null || tackle != null && !tackle.winding()) {
            return false;
        }
        letGo++;
        if (letGo <= (swing.swinging() ? WAITS_SWINGING : WAITS)) {
            return true;
        }
        ItemStack rod = player.getUseItem();
        Vec3 way = new Vec3(hand.direction());
        double level = way.horizontalDistance();
        Vec3 heading = level >= LEVEL ? way : WorldHands.head().map(WorldHead::forward).orElse(way);
        float pitch = Mth.clamp((float) (-Mth.atan2(way.y, level) * Mth.RAD_TO_DEG), -BUTTON_PITCH, BUTTON_PITCH);
        cast(angler, (float) (Mth.atan2(-heading.x, heading.z) * Mth.RAD_TO_DEG), pitch, Cast.held(TackleEntity.isPole(rod), player.getTicksUsingItem() - letGo + 1));
        return false;
    }
}
