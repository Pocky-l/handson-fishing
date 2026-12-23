package com.pockyl.handson_fishing.client.vr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.client.rod.CastMotion;
import com.pockyl.handson_fishing.client.rod.HandRig;
import com.pockyl.handson_fishing.client.rod.RodBend;
import com.pockyl.handson_fishing.client.rod.RodExtras;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.pockyl.handson_fishing.port.Clamp;

/**
 * A rod in one of the player's tracked hands (VR) as it is this frame: where it lies ({@link RodGrip}), how it is bent and where its tip
 * is, in the world. Worked out once a frame before anything is drawn and read by both eyes, so the rod, the line, the float and
 * the fish on it are at one place for them. The hand is the rod's whole pose; what moves by itself is the bend: toward the fish by
 * the line's load ({@link CastMotion#bend}), and a little against the hand's own swing, as a springy rod lags behind it.
 */
public final class HeldRod implements HandRig.Rod {
    private static final HeldRod[] RODS = new HeldRod[InteractionHand.values().length];
    /** A frame older than this says nothing of now: the rod was not drawn lately. */
    private static final long FRESH_NANOS = 150_000_000L;
    /** The flex: swings a second and damping of the tip against the hand, and seconds the hand's motion is evened over first. */
    private static final double FLEX_STIFF = Mth.square(2.0D * Math.PI * 3.2D);
    private static final double FLEX_DAMP = 2.0D * 0.35D * 2.0D * Math.PI * 3.2D;
    private static final double FLEX_EVEN = 0.03D;
    private static final double FLEX_STEP = 1.0D / 240.0D;
    /** Metres the tip may lag before it bends the rod (a hand's tremble), pixels of lag at a full bend, the most of a bend. */
    private static final double FLEX_FREE = 0.006D;
    private static final double FLEX_FULL = 8.0D;
    private static final double FLEX_MOST = 0.45D;
    /** Metres a second nobody swings a tip at: the game moved the player (a teleport, a snap turn), the rod flexes from none of it. */
    private static final double JUMP_SPEED = 40.0D;
    /** Seconds the way of the line's load, and of what hangs from the tip, is eased over. */
    private static final double LOAD_EVEN = 0.06D;
    private static final double FACING_EVEN = 0.25D;
    private static final float MOST_BEND = 1.2F;
    /** The line this far off the rod's own way (a sine) bends it in full. */
    private static final float BENDS_ASIDE = 0.4F;
    /** How far the main hand must be to a side of the other (metres), and for how long (metre seconds), to be taken for that hand. */
    private static final double ASIDE = 0.12D;
    private static final double ASIDE_FOR = 0.25D;

    /** How sure it is that the main hand is the left one: above 0 it is. NaN before a world asked. */
    private static double mainLeft = Double.NaN;
    /** What was worked out has been drawn: when the look is asked next it is about another frame. */
    private static boolean drawn = true;
    private static long frameNanos;
    /** Where the player stood in that frame. */
    private static Vec3 feet = Vec3.ZERO;

    private final InteractionHand hand;
    private ItemStack stack = ItemStack.EMPTY;
    private Vec3 palm = Vec3.ZERO;
    /** The palm as the hand's work has it, to tell which moment a tick's pose is of. */
    private Vec3 worked = Vec3.ZERO;
    private boolean left;
    private float size;
    private float scale;
    /** From the rod's pixels to the world's axes, from the palm; and back. */
    private final Matrix4f toWorld = new Matrix4f();
    private final Matrix4f toModel = new Matrix4f();
    /** The bend of the line's load and of the hand's swing, across the rod (model x and z), 1 a full bend. */
    private final Vector3f load = new Vector3f();
    private final Vector3f flex = new Vector3f();
    @Nullable
    private RodBend bend;
    private Vec3 tip = Vec3.ZERO;
    /** The same of the straight rod: where the hand has it, whatever pulls at it. */
    private Vec3 straightTip = Vec3.ZERO;
    /** Level, unit: from the tip back toward the angler; what hangs there turns its face this way. */
    private Vec3 facing = Vec3.ZERO;
    /** The springy tip: the straight rod's tip evened, where the tip lags, and its speed, from the player. */
    private Vec3 evened = Vec3.ZERO;
    private Vec3 straight = Vec3.ZERO;
    private Vec3 lagging = Vec3.ZERO;
    private Vec3 speed = Vec3.ZERO;
    private boolean started;
    /** What hangs from its line, and whether the rod is being built in the hand: then that hangs near the reel. */
    private final HandRig rig = new HandRig();
    private boolean building;

    private HeldRod(InteractionHand hand) {
        this.hand = hand;
    }

    /** The rod in {@code hand} as last worked out, or null when it holds none that the mod draws there. */
    @Nullable
    public static HeldRod in(InteractionHand hand) {
        return WorldHands.isTracking() && System.nanoTime() - frameNanos < FRESH_NANOS ? RODS[hand.ordinal()] : null;
    }

    /** The rod {@code player} fishes with, when it is in a tracked hand of the local player; else null. */
    @Nullable
    public static HeldRod of(@Nullable Player player) {
        InteractionHand hand = player == null || player != Minecraft.getInstance().player ? null : AnglerLink.rodHand(player);
        return hand == null ? null : in(hand);
    }

    /** The frame's first picture begins: the hands are where both eyes will see them. */
    public static void beforeLevel(float partialTick) {
        frame(partialTick);
    }

    /** The look is asked about the frame; it was worked out already unless something kept the level's beginning from being told. */
    static void beforeHands(float partialTick) {
        if (drawn) {
            frame(partialTick);
        }
    }

    /** The rod was drawn as this frame has it. */
    public static void drawn() {
        drawn = true;
    }

    private static void frame(float partialTick) {
        long now = System.nanoTime();
        double dt = Math.min(0.1D, (now - frameNanos) / 1.0E9D);
        frameNanos = now;
        drawn = false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !WorldHands.isTracking()) {
            RODS[0] = null;
            RODS[1] = null;
            mainLeft = Double.NaN;
            CrankHand.drop();
            return;
        }
        feet = player.getPosition(partialTick);
        tellSide(player, dt);
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            WorldHand at = RodExtras.draws(stack, player) ? WorldHands.drawnHand(hand).orElse(null) : null;
            if (at == null) {
                RODS[hand.ordinal()] = null;
                continue;
            }
            HeldRod rod = RODS[hand.ordinal()];
            if (rod == null) {
                rod = new HeldRod(hand);
                RODS[hand.ordinal()] = rod;
            }
            rod.stack = stack;
            rod.update(player, at, dt, partialTick);
        }
        CrankHand.frame(of(player), dt);
        RodHandling.get().frame(player, now, feet);
    }

    /**
     * Which of the hands is the left one: a VR mod may give the main hand to either controller whatever the game's own setting says,
     * and only where the hands are tells. Never while a line is out, when the hands cross at the reel.
     */
    private static void tellSide(LocalPlayer player, double dt) {
        if (Double.isNaN(mainLeft)) {
            mainLeft = player.getMainArm() == HumanoidArm.LEFT ? ASIDE_FOR : -ASIDE_FOR;
        }
        WorldHand main = WorldHands.drawnHand(InteractionHand.MAIN_HAND).orElse(null);
        WorldHand off = WorldHands.drawnHand(InteractionHand.OFF_HAND).orElse(null);
        if (main == null || off == null || AnglerLink.fishing(player)) {
            return;
        }
        WorldHands.head().ifPresent(head -> {
            double toLeft = off.position().subtract(main.position()).dot(head.forward().cross(head.up())) / WorldHands.scale();
            if (Math.abs(toLeft) > ASIDE) {
                mainLeft = Clamp.clamp(mainLeft + toLeft * dt, -ASIDE_FOR, ASIDE_FOR);
            }
        });
    }

    /** Whether that hand is the left one, as far as is known: a rod in the left hand is mirrored, a fish in it looks the other way. */
    static boolean isLeft(InteractionHand hand) {
        return mainLeft > 0.0D == (hand == InteractionHand.MAIN_HAND);
    }

    /** The rod's pixels to the world's axes, from the palm of a hand turned by {@code turn}. */
    private Matrix4f lie(Quaternionfc turn, Matrix4f into) {
        return into.rotation(turn).scale(scale).mul(RodGrip.matrix(left, Config.vrRodAngle(), size, Config.vrRodHold()));
    }

    private void update(LocalPlayer player, WorldHand at, double dt, float partialTick) {
        palm = at.position();
        worked = WorldHands.hand(hand).map(WorldHand::position).orElse(palm);
        left = isLeft(hand);
        size = Config.vrRodSize();
        scale = WorldHands.scale();
        lie(at.rotation(), toWorld).invert(toModel);
        straightTip = world(new Vector3f(RodLayout.TIP));
        flex(straightTip.subtract(player.getPosition(partialTick)), dt);
        load(player, straightTip, dt, partialTick);
        Vector3f all = new Vector3f(load).add(flex);
        if (all.length() > MOST_BEND) {
            all.normalize(MOST_BEND);
        }
        bend = RodBend.toward(all.x, all.z);
        Vector3f top = new Vector3f(RodLayout.TIP);
        tip = world(bend == null ? top : bend.apply(top));
        Vec3 back = RodGrip.way(at.rotation(), Config.vrRodAngle()).multiply(-1.0D, 0.0D, -1.0D);
        if (facing == Vec3.ZERO) {
            facing = back.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 0.0D, 1.0D) : back.normalize();
        } else if (back.length() > 0.3D) {
            // Upright, the rod has no way of its own to face against: the last one stands.
            Vec3 eased = facing.lerp(back.normalize(), 1.0D - Math.exp(-dt / FACING_EVEN));
            facing = eased.lengthSqr() < 1.0E-4D ? back.normalize() : eased.normalize();
        }
        building = DiegesisClient.heldStation(stack).map(StationView::isOnHand).orElse(false);
        RodParts parts = RodParts.of(stack);
        if (parts != null) {
            rig.frame(this, parts, player, hand, tip, building, dt);
        }
        started = true;
    }

    /** The springy tip follows the hand: it lags as the hand speeds up, swings past as it stops, and heeds no tremble. */
    private void flex(Vec3 to, double dt) {
        if (!started || dt <= 0.0D) {
            evened = to;
            lagging = to;
            straight = to;
            speed = Vec3.ZERO;
            return;
        }
        Vec3 moved = to.subtract(straight);
        straight = to;
        if (moved.length() > JUMP_SPEED * scale * Math.max(dt, 0.02D)) {
            evened = evened.add(moved);
            lagging = lagging.add(moved);
            return;
        }
        Vec3 before = evened;
        evened = evened.lerp(to, 1.0D - Math.exp(-dt / FLEX_EVEN));
        Vec3 pace = evened.subtract(before).scale(1.0D / dt);
        int steps = Mth.ceil(dt / FLEX_STEP);
        double step = dt / steps;
        for (int i = 1; i <= steps; i++) {
            Vec3 at = before.lerp(evened, (double) i / steps);
            speed = speed.add(at.subtract(lagging).scale(FLEX_STIFF * step)).add(pace.subtract(speed).scale(FLEX_DAMP * step));
            lagging = lagging.add(speed.scale(step));
        }
        Vec3 lag = lagging.subtract(evened);
        double length = lag.length();
        double free = FLEX_FREE * scale;
        Vector3f across = toModel.transformDirection(lag.toVector3f());
        across.y = 0.0F;
        if (length <= free || across.lengthSquared() < 1.0E-8F) {
            flex.zero();
            return;
        }
        double amount = Math.min(FLEX_MOST, across.length() * (length - free) / length / FLEX_FULL);
        flex.set(across.normalize((float) amount));
    }

    /** The line's load bends the rod toward the float, or down under a catch that hangs from it. */
    private void load(LocalPlayer player, Vec3 straightTip, double dt, float partialTick) {
        TackleEntity tackle = AnglerLink.rodHand(player) == hand ? AnglerLink.of(player) : null;
        float amount = tackle == null || HandCatch.isTaken(tackle) ? 0.0F : CastMotion.bend(player, partialTick);
        Vector3f want = new Vector3f();
        if (amount > 0.0F) {
            Vec3 to = tackle.state() == TackleState.LIFT ? new Vec3(0.0D, -1.0D, 0.0D)
                    : tackle.getPosition(partialTick).subtract(straightTip);
            Vector3f across = toModel.transformDirection(to.toVector3f()).normalize();
            across.y = 0.0F;
            // Pointed straight at the fish a rod does not bend: the line pulls along it.
            float aside = across.length();
            if (aside > 1.0E-3F) {
                want.set(across.normalize(amount * Math.min(1.0F, aside / BENDS_ASIDE)));
            }
        }
        load.lerp(want, started ? (float) (1.0D - Math.exp(-dt / LOAD_EVEN)) : 1.0F);
    }

    /** A point of the rod (its pixels, the bend not in it) in the world. */
    @Override
    public Vec3 world(Vector3f pixels) {
        return palm.add(new Vec3(toWorld.transformPosition(new Vector3f(pixels))));
    }

    /** A point of the world in the rod's pixels. */
    @Override
    public Vector3f pixels(Vec3 world) {
        return toModel.transformPosition(world.subtract(palm).toVector3f());
    }

    /** How many of the rod's pixels a metre of the player is. */
    public float metre() {
        return 16.0F / size;
    }

    /** A point of the world from the crank's axle in the rod's own frame, in metres of the player, the axle along X. */
    Vec3 fromAxle(Vec3 at) {
        return fromAxle(toModel, palm, at);
    }

    /** The same with the rod as it lies in {@code rodHand} at this very moment: in a tick, where no frame is drawn. */
    Vec3 fromAxle(WorldHand rodHand, Vec3 at) {
        return fromAxle(lie(rodHand.rotation(), new Matrix4f()).invert(), rodHand.position(), at);
    }

    private Vec3 fromAxle(Matrix4f model, Vec3 from, Vec3 at) {
        Vector3f pixels = model.transformPosition(at.subtract(from).toVector3f());
        return new Vec3(pixels.sub(RodGrip.AXIS, RodGrip.AXLE_Y, RodGrip.AXLE_Z)).scale(size / 16.0D);
    }

    /** Where the line leaves the rod, in the world. */
    public Vec3 tip() {
        return tip;
    }

    /** The tip with the rod's bend left out: what the hand does, for the server. */
    Vec3 straightTip() {
        return straightTip;
    }

    /** From where, at {@code at} near the tip, what hangs there shows its face: back over the rod, the same for both eyes. */
    public Vec3 viewer(Vec3 at) {
        return at.add(facing.scale(2.0D));
    }

    /** The same for the rig of this rod wherever it hangs now, in the rod's pixels: what is at the hand turns to the head. */
    public Vector3f viewer() {
        Vector3f back = pixels(viewer(tip));
        return WorldHands.head().map(head -> back.lerp(pixels(head.position()), rig.share())).orElse(back);
    }

    /** What hangs from its line. */
    public HandRig rig() {
        return rig;
    }

    /** Whether it is being built in the hand it is in. */
    public boolean building() {
        return building;
    }

    /** A pixel of the held rod in pixels of the world. */
    @Override
    public float pixel() {
        return size * scale;
    }

    /** The reel on the rod, null for a pole. */
    @Nullable
    String reel() {
        RodParts parts = RodParts.of(stack);
        return parts == null ? null : parts.reel();
    }

    InteractionHand hand() {
        return hand;
    }

    public Vec3 palm() {
        return palm;
    }

    /** Whether that hand is the left one: the rod in it is mirrored. */
    public boolean left() {
        return left;
    }

    @Override
    @Nullable
    public RodBend bend() {
        return bend;
    }

    Matrix4f toWorld() {
        return new Matrix4f(toWorld);
    }

    /** From the world's axes, measured from the palm, to the rod's pixels. */
    public Matrix4f toModel() {
        return new Matrix4f(toModel);
    }

    /** When a pose was taken, and where the player's feet were then. */
    record Moment(long nanos, Vec3 feet) {
    }

    /**
     * The moment of the pose a tick reads, the hand being at {@code position}: a VR mod tells the last frame's until the next one is
     * drawn, and against the player's place of the tick a walk would count as the hand's motion.
     */
    static Moment moment(LocalPlayer player, InteractionHand hand, Vec3 position) {
        HeldRod rod = RODS[hand.ordinal()];
        return rod != null && position.equals(rod.worked) ? new Moment(frameNanos, feet) : new Moment(System.nanoTime(), player.position());
    }
}
