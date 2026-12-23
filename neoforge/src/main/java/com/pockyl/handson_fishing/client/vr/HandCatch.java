package com.pockyl.handson_fishing.client.vr;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.HandLook;
import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.WorldHead;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Release;
import com.pockyl.handson_fishing.client.rod.CatchSwing;
import com.pockyl.handson_fishing.client.rod.HungFish;
import com.pockyl.handson_fishing.client.rod.HungFish.Lie;
import com.pockyl.handson_fishing.client.rod.RodTips;
import com.pockyl.handson_fishing.client.rod.TackleRenderer;
import com.pockyl.handson_fishing.client.tackle.WaterCues;
import com.pockyl.handson_fishing.hands.CatchReach;
import com.pockyl.handson_fishing.hands.HandsNetwork;
import com.pockyl.handson_fishing.registry.FishingSounds;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The catch taken off the hook by a tracked hand (VR). It swings over to a hand held out for it ({@link CatchReach}); shut on it, the hand
 * has it, and what is in the hand from then on is a picture: the server landed the catch into the inventory at once
 * ({@link HandsNetwork.Take}), so nothing that happens to the hand loses or doubles it. Opened, the hand lets a fish fall, and when
 * that is into water in reach the server is told ({@link HandsNetwork.LetGo}); anything else goes to the belly, where the inventory
 * is. A catch that waited for a hand and was taken otherwise goes there from the hook, and so everybody sees it.
 */
@EventBusSubscriber(modid = HandsOnFishing.MOD_ID, value = Dist.CLIENT)
public final class HandCatch {
    /** Seconds the catch takes from the hook into the hand, and from the hand (or the hook) to the belly. */
    private static final double CATCH = 0.15D;
    private static final double AWAY = 0.28D;
    /** The most the hand holds of a fish and of a thing, metres of the player: a giant is made smaller, or it would be in the face. */
    private static final float LONGEST = 0.55F;
    private static final float LARGEST = 0.36F;
    /** A fish lies in the fist, its belly so many metres over the palm, its side turned up to the eyes by so many degrees. */
    private static final float FIST = 0.02F;
    private static final float SHOWS = -35.0F;
    private static final float THING_SHOWS = -20.0F;
    /** Ticks of a fish's beating in the hand, between two of them, and degrees it throws itself about at the first. */
    private static final int BEATS = 10;
    private static final int RESTS = 24;
    private static final int RESTS_MORE = 46;
    private static final float THROWS = 16.0F;
    /** Ticks after which it has tired, and the least it still beats. */
    private static final float TIRES = 400.0F;
    private static final float TIRED = 0.35F;
    /** Its tail: ticks of swimming a second, at rest and beating. */
    private static final float TAIL_REST = 12.0F;
    private static final float TAIL_BEATS = 64.0F;
    /** Ticks before the server's {@link Release#IN_HAND} at which a fish is not let go any more: it goes with the rest. */
    private static final int LATE = 40;
    /** Falling: metres a second squared; the fastest it is thrown; a hand slower than this only opens; seconds looked ahead. */
    private static final double FALLS = 10.0D;
    private static final double THROWN = 4.0D;
    private static final double STILL = 0.6D;
    private static final double AHEAD = 1.5D;
    private static final double STEP = 0.03D;
    /** Ticks the server has to land what the hand took; after them a fish in the water waits no more, and a hand has nothing. */
    private static final int WAITS = 60;
    /** Where the inventory is, from the head: metres down and ahead. */
    private static final double BELLY_DOWN = 0.55D;
    private static final double BELLY_AHEAD = 0.2D;

    private static final Map<Integer, Hung> HUNG = new HashMap<>();
    private static final Held[] HELD = new Held[InteractionHand.values().length];
    private static final List<Flight> FLIGHTS = new ArrayList<>();
    /** The tackle whose catch is off the hook, in the hand: it hangs there no more, whatever the server says still. */
    @Nullable
    private static TackleEntity taken;
    private static int takenTicks;
    /** Whether the free hand was within grasp a tick ago. */
    private static boolean near;
    private static long frameNanos;

    private HandCatch() {
    }

    /**
     * A catch as it was last drawn on the hook, for a hand to take or to be seen going to its angler.
     *
     * @param way   the way it hangs, from the hook
     * @param below blocks from the float's tie point to the catch's middle
     */
    private record Hung(TackleEntity tackle, ItemStack stack, Lie lie, Vec3 way, double length, double thick, double below) {
    }

    /** What a picture shows: the catch, its stand-in when it is a fish with a model, its size on the hook, how long and thick it is there. */
    private record Picture(ItemStack stack, @Nullable Entity fish, float size, double length, double thick) {
        static Picture of(Hung hung) {
            return new Picture(hung.stack, HungFish.standIn(hung.stack.getItem(), hung.tackle.level()), hung.lie.size(), hung.length, hung.thick);
        }

        /** The size it is held at, {@code scale} blocks a metre. */
        float held(float scale) {
            return fish != null ? Math.min(size, LONGEST * scale / (float) length * size) : Math.min(size, LARGEST * scale);
        }
    }

    /** A catch in a hand. */
    private static final class Held {
        private final InteractionHand hand;
        private final TackleEntity tackle;
        private final Picture picture;
        private final Lie from;
        private double since;
        private Lie lie;
        private int ticks;
        private int beat = -6;
        private float tail;

        private Held(InteractionHand hand, Hung hung) {
            this.hand = hand;
            tackle = hung.tackle;
            picture = Picture.of(hung);
            from = hung.lie;
            lie = from;
        }

        private boolean swims() {
            return ticks < Release.IN_HAND - LATE && LiveFish.typeOf(picture.stack.getItem()).isPresent();
        }

        /** How hard it beats now, 0 to 1. */
        private float beats(float partialTick) {
            float age = beat + partialTick;
            return picture.fish == null || beat < 0 || age >= BEATS ? 0.0F : strength() * (1.0F - age / BEATS);
        }

        private float strength() {
            return Math.max(TIRED, 1.0F - ticks / TIRES);
        }
    }

    /** A catch on its way out of a hand or off a hook: to its angler, or down into the water. */
    private static final class Flight {
        private final Picture picture;
        private final Lie from;
        private final Player angler;
        private final double lasts;
        /** Its way through the air at first (blocks a second) and what draws it down; null when it goes to its angler. */
        @Nullable
        private final Vec3 thrown;
        private final double falls;
        /** The tackle that must be landed before the server is told, and where in the water it fell. */
        @Nullable
        private final TackleEntity tackle;
        private final Vec3 water;
        private double age;
        private int waited;

        private Flight(Picture picture, Lie from, Player angler, double lasts, @Nullable Vec3 thrown, double falls, @Nullable TackleEntity tackle,
                Vec3 water) {
            this.picture = picture;
            this.from = from;
            this.angler = angler;
            this.lasts = lasts;
            this.thrown = thrown;
            this.falls = falls;
            this.tackle = tackle;
            this.water = water;
        }

        private Lie lie(float partialTick) {
            float t = (float) Math.min(1.0D, age / lasts);
            if (thrown != null) {
                Vec3 at = from.middle().add(thrown.scale(age)).add(0.0D, -falls * age * age / 2.0D, 0.0D);
                Vec3 way = thrown.add(0.0D, -falls * lasts, 0.0D).normalize();
                Quaternionf dives = new Quaternionf().rotationTo(from.turn().transform(new Vector3f(0.0F, 0.0F, 1.0F)), way.toVector3f())
                        .mul(from.turn());
                return new Lie(at, new Quaternionf(from.turn()).slerp(dives, t), from.size());
            }
            float eased = t * t * (3.0F - 2.0F * t);
            return new Lie(from.middle().lerp(belly(angler, partialTick), eased), from.turn(), from.size() * (1.0F - 0.7F * eased));
        }
    }

    // ---- On the hook ----

    /** Whether the renderer is to tell how it draws this catch ({@link #hung}): a tracked hand may come for it. */
    public static boolean minds(TackleEntity tackle) {
        return tackle.waits() || HeldRod.of(tackle.angler()) != null;
    }

    /** The catch of {@code tackle} was drawn hanging so, {@code way} from the hook, its float tied {@code below} blocks over its middle. */
    public static void hung(TackleEntity tackle, ItemStack stack, Lie lie, Vec3 way, double length, double thick, double below) {
        HUNG.put(tackle.getId(), new Hung(tackle, stack, lie, way, length, thick, below));
    }

    /** Whether the catch of {@code tackle} is off its hook already, in a hand. */
    public static boolean isTaken(TackleEntity tackle) {
        return tackle == taken;
    }

    /** How the catch hanging from {@code tip} swings over to the free hand held out for it. */
    public static CatchSwing.Pull pull(TackleEntity tackle, Vec3 tip) {
        Hung hung = HUNG.get(tackle.getId());
        LocalPlayer player = Minecraft.getInstance().player;
        if (hung == null || !tackle.waits() || isTaken(tackle) || player == null || tackle != AnglerLink.of(player) || HeldRod.of(player) == null) {
            return CatchSwing.Pull.NONE;
        }
        InteractionHand free = free(player);
        WorldHand at = WorldHands.drawnHand(free).orElse(null);
        if (at == null || at.closed() || HELD[free.ordinal()] != null) {
            return CatchSwing.Pull.NONE;
        }
        double scale = WorldHands.scale();
        Vec3 plumb = tip.add(0.0D, -CatchSwing.LINE - hung.below, 0.0D);
        double share = CatchReach.comes(WorldHands.head().map(WorldHead::position).orElseGet(player::getEyePosition), at.position(), plumb, scale);
        return share <= 0.0D ? CatchSwing.Pull.NONE : new CatchSwing.Pull(CatchReach.tie(tip, at.position(), hung.below, scale), share);
    }

    private static InteractionHand free(Player player) {
        return AnglerLink.rodHand(player) == InteractionHand.OFF_HAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    // ---- The hand ----

    /** Whether the catch is to hang until a hand takes it: it is out of the water, and the free hand is there. */
    static boolean waitsFor(LocalPlayer player, TackleEntity tackle) {
        return tackle.state() == TackleState.LIFT && !tackle.caught().isEmpty() && WorldHands.drawnHand(free(player)).isPresent();
    }

    /** Whether the free hand, shut now at {@code hand}, has the catch. */
    static boolean reaches(LocalPlayer player, WorldHand hand) {
        TackleEntity tackle = AnglerLink.of(player);
        Hung hung = tackle == null ? null : HUNG.get(tackle.getId());
        return hung != null && tackle.state() == TackleState.LIFT && !isTaken(tackle) && hand.hand() == free(player)
                && HELD[hand.hand().ordinal()] == null && HandsLink.available()
                && CatchReach.grasps(hand.position(), hung.lie.middle(), hung.way, hung.length, hung.thick, WorldHands.scale());
    }

    /** The free hand shut on the catch: it is the hand's, and the server lands it. */
    static void take(LocalPlayer player, InteractionHand hand) {
        TackleEntity tackle = AnglerLink.of(player);
        Hung hung = tackle == null ? null : HUNG.remove(tackle.getId());
        if (hung == null || !HandsLink.send(new HandsNetwork.Take())) {
            return;
        }
        taken = tackle;
        takenTicks = 0;
        Held held = new Held(hand, hung);
        HELD[hand.ordinal()] = held;
        // Its weight gone, the float jumps on the line.
        CatchSwing.kick(tackle.getId(), new Vec3(0.0D, TackleRenderer.POP_KICK, 0.0D));
        WaterCues.unhooked(tackle);
        float weighs = (float) Mth.clamp(hung.length / 1.2D, 0.3D, 1.0D);
        RodFeel.feel(hand, HandFeel.POP, 1.0F);
        RodFeel.feel(hand, HandFeel.THUD, weighs);
        RodFeel.rod(tackle, HandFeel.BUMP, weighs);
    }

    static boolean isHeldBy(InteractionHand hand) {
        return HELD[hand.ordinal()] != null;
    }

    /**
     * The hand opened, or is a hand no more (a screen came up, the tracking is lost): a fish let go over water falls into it, all else
     * goes to the inventory it is in already.
     */
    static void open(InteractionHand hand) {
        Held held = HELD[hand.ordinal()];
        HELD[hand.ordinal()] = null;
        LocalPlayer player = Minecraft.getInstance().player;
        if (held == null || player == null) {
            return;
        }
        WorldHand at = WorldHands.hand(hand).orElse(null);
        Flight falls = at == null || !held.swims() || !isThere(player, held) ? null : falls(player, held, at);
        if (falls != null) {
            FLIGHTS.add(falls);
            RodFeel.feel(hand, HandFeel.SOFT, 1.0F);
            return;
        }
        FLIGHTS.add(new Flight(held.picture, held.lie, player, AWAY, null, 0.0D, null, Vec3.ZERO));
        sound(held.lie.middle(), SoundEvents.BUNDLE_INSERT, 0.5F, 1.0F);
        RodFeel.feel(hand, HandFeel.TICK, 1.0F);
    }

    /** Whether the player has a fish of this kind to let go still: it may have gone into a bucket, a chest, or somebody else's hands. */
    private static boolean isThere(LocalPlayer player, Held held) {
        Item kind = held.picture.stack.getItem();
        return !held.tackle.isRemoved() || player.getInventory().hasAnyOf(Set.of(kind)) || !player.level().getEntitiesOfClass(ItemEntity.class,
                player.getBoundingBox().inflate(4.0D), lying -> lying.getItem().is(kind)).isEmpty();
    }

    /** The fish's way from the opening hand into water it may be let go in, thrown along with the hand; null when it falls elsewhere. */
    @Nullable
    private static Flight falls(LocalPlayer player, Held held, WorldHand hand) {
        double scale = WorldHands.scale();
        Vec3 thrown = hand.velocity().scale(20.0D);
        double speed = thrown.length();
        thrown = speed < STILL * scale ? Vec3.ZERO : thrown.scale(Math.min(1.0D, THROWN * scale / speed));
        double falls = FALLS * scale;
        Vec3 from = held.lie.middle();
        Vec3 before = from;
        for (double age = STEP; age <= AHEAD; age += STEP) {
            Vec3 now = from.add(thrown.scale(age)).add(0.0D, -falls * age * age / 2.0D, 0.0D);
            BlockHitResult hit = player.level().clip(new ClipContext(before, now, ClipContext.Block.COLLIDER, ClipContext.Fluid.SOURCE_ONLY, player));
            if (hit.getType() != HitResult.Type.MISS) {
                Vec3 at = hit.getLocation();
                boolean water = player.level().getFluidState(hit.getBlockPos()).is(FluidTags.WATER)
                        && Release.spot(player.level(), player, at.subtract(player.getEyePosition())) != null;
                return water ? new Flight(held.picture, held.lie, player, age, thrown, falls, held.tackle, at) : null;
            }
            before = now;
        }
        return null;
    }

    // ---- Ticks and frames ----

    /** Once a client tick. */
    static void tick(@Nullable LocalPlayer player) {
        ClientLevel level = Minecraft.getInstance().level;
        if (player == null || level == null || !player.isAlive()) {
            clear();
            return;
        }
        for (Iterator<Hung> all = HUNG.values().iterator(); all.hasNext();) {
            Hung hung = all.next();
            Player angler = hung.tackle.angler();
            if (hung.tackle.level() != level || hung.tackle.state() != TackleState.LIFT) {
                all.remove();
            } else if (hung.tackle.isRemoved()) {
                all.remove();
                if (hung.tackle.waits() && angler != null && angler.isAlive()) {
                    // Its time was up, or the button took it: landed, seen going to its angler.
                    FLIGHTS.add(new Flight(Picture.of(hung), hung.lie, angler, AWAY, null, 0.0D, null, Vec3.ZERO));
                }
            }
        }
        for (InteractionHand hand : InteractionHand.values()) {
            Held held = HELD[hand.ordinal()];
            if (held == null) {
                continue;
            }
            beat(level, held);
            if (held.tackle.level() != level || held.tackle == taken && takenTicks >= WAITS) {
                // Another world, or the server never gave it to the hand: it hangs on the hook still.
                HELD[hand.ordinal()] = null;
            }
        }
        if (taken != null && (taken.isRemoved() || takenTicks++ >= WAITS)) {
            taken = null;
        }
        FLIGHTS.removeIf(flight -> flight.age >= flight.lasts && arrived(player, flight));
        TackleEntity tackle = AnglerLink.of(player);
        WorldHand hand = tackle == null || tackle.state() != TackleState.LIFT ? null : WorldHands.hand(free(player)).orElse(null);
        boolean reaches = hand != null && !hand.closed() && reaches(player, hand);
        if (reaches && !near) {
            // It can be had from here.
            RodFeel.feel(hand.hand(), HandFeel.TICK, 1.0F);
        }
        near = reaches;
    }

    private static void beat(ClientLevel level, Held held) {
        held.ticks++;
        if (held.picture.fish == null || held.ticks > Release.IN_HAND) {
            held.beat = -1;
            return;
        }
        RandomSource random = level.random;
        held.beat++;
        if (held.beat == 0) {
            sound(held.lie.middle(), FishingSounds.THRASH.get(), 0.3F * held.strength(), 1.2F + random.nextFloat() * 0.2F);
        }
        if (held.beat >= 0 && held.beat < BEATS && held.beat % 2 == 0) {
            RodFeel.feel(held.hand, held.beat % 4 == 0 ? HandFeel.THUD : HandFeel.SOFT, held.strength() * (1.0F - (float) held.beat / BEATS));
        }
        if (held.beat >= BEATS) {
            held.beat = -RESTS - random.nextInt(RESTS_MORE);
        }
    }

    /** What reached its end: true when nothing more is to come of it. */
    private static boolean arrived(LocalPlayer player, Flight flight) {
        if (flight.thrown == null) {
            return true;
        }
        if (flight.tackle != null && !flight.tackle.isRemoved() && flight.waited++ < WAITS) {
            // Taken a moment ago: the server has yet to land it, and lets go only what is landed.
            return false;
        }
        HandsLink.send(new HandsNetwork.LetGo(flight.water.subtract(player.getEyePosition())));
        return true;
    }

    private static void clear() {
        HUNG.clear();
        FLIGHTS.clear();
        HELD[0] = null;
        HELD[1] = null;
        taken = null;
        near = false;
    }

    /** The frame begins (both eyes' first): every picture is put where it is in it. */
    public static void beforeLevel(float partialTick) {
        long now = System.nanoTime();
        double dt = Minecraft.getInstance().isPaused() ? 0.0D : Math.min(0.1D, (now - frameNanos) / 1.0E9D);
        frameNanos = now;
        for (Held held : HELD) {
            WorldHand at = held == null ? null : WorldHands.drawnHand(held.hand).orElse(null);
            if (at != null) {
                held.since += dt;
                float beats = held.beats(partialTick);
                held.tail += (float) (dt * Mth.lerp(beats, TAIL_REST * held.strength(), TAIL_BEATS));
                held.lie = inHand(held, at, beats);
            }
        }
        for (Flight flight : FLIGHTS) {
            flight.age += dt;
        }
    }

    /** How the catch lies in the hand: a fish across the fist, its head to the middle of the view; a thing upright on it. */
    private static Lie inHand(Held held, WorldHand hand, float beats) {
        float scale = WorldHands.scale();
        Picture picture = held.picture;
        float size = picture.held(scale);
        Quaternionf turn = new Quaternionf(hand.rotation());
        float over;
        if (picture.fish != null) {
            float thrown = beats * THROWS * Mth.sin(held.tail * 0.9F);
            turn.rotateX(SHOWS * Mth.DEG_TO_RAD).rotateY(((HeldRod.isLeft(held.hand) ? 90.0F : -90.0F) + thrown) * Mth.DEG_TO_RAD)
                    .rotateZ(thrown * 0.6F * Mth.DEG_TO_RAD);
            over = FIST * scale + 0.3F * (float) picture.thick * size / picture.size;
        } else {
            turn.rotateX(THING_SHOWS * Mth.DEG_TO_RAD);
            over = FIST * scale + 0.3F * size;
        }
        Vector3f off = hand.rotation().transform(new Vector3f(0.0F, over, -0.03F * scale));
        Vec3 middle = hand.position().add(off.x, off.y, off.z);
        double t = Math.min(1.0D, held.since / CATCH);
        float eased = (float) (t * t * (3.0D - 2.0D * t));
        return new Lie(held.from.middle().lerp(middle, eased), new Quaternionf(held.from.turn()).slerp(turn, eased),
                Mth.lerp(eased, held.from.size(), size));
    }

    /** Where {@code angler}'s inventory is: at the belly under the head of a player with tracked hands, else in the body. */
    public static Vec3 belly(Player angler, float partialTick) {
        Vec3 own = angler != Minecraft.getInstance().player ? null : WorldHands.head().map(head -> {
            Vec3 ahead = head.forward().multiply(1.0D, 0.0D, 1.0D);
            double scale = WorldHands.scale();
            return head.position().add(0.0D, -BELLY_DOWN * scale, 0.0D)
                    .add(ahead.lengthSqr() < 1.0E-4D ? Vec3.ZERO : ahead.normalize().scale(BELLY_AHEAD * scale));
        }).orElse(null);
        return own != null ? own : angler.getPosition(partialTick).add(0.0D, angler.getBbHeight() * 0.6D, 0.0D);
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent.AfterEntities event) {
        if (HELD[0] == null && HELD[1] == null && FLIGHTS.isEmpty()
                || !RodTips.cameraPass()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        SceneBuffers scene = buffers::getBuffer;
        SubmitNodeCollector collector = scene.submits();
        CameraRenderState camera = event.getLevelRenderState().cameraRenderState;
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        for (Held held : HELD) {
            if (held != null) {
                draw(held.picture, held.lie, held.tail, camera, event.getPoseStack(), collector);
            }
        }
        for (Flight flight : FLIGHTS) {
            if (flight.age < flight.lasts) {
                draw(flight.picture, flight.lie(partialTick), (float) flight.age * TAIL_BEATS, camera, event.getPoseStack(), collector);
            }
        }
        buffers.endBatch();
    }

    private static void draw(Picture picture, Lie lie, float tail, CameraRenderState cameraState, PoseStack pose, SubmitNodeCollector collector) {
        Vec3 camera = cameraState.pos;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        BlockPos pos = BlockPos.containing(lie.middle());
        // A hand in a wall: there is no light in there, the eyes' is taken.
        int light = LevelRenderer.getLightColor(level, level.getBlockState(pos).isSolidRender() ? BlockPos.containing(camera) : pos);
        if (picture.fish != null) {
            HungFish.drawAt(picture.fish, lie, camera, pose, collector, cameraState, light, tail);
            return;
        }
        pose.pushPose();
        pose.translate(lie.middle().x - camera.x, lie.middle().y - camera.y, lie.middle().z - camera.z);
        pose.mulPose(lie.turn());
        if (TackleRenderer.diagonal(picture.stack)) {
            pose.mulPose(Axis.ZP.rotationDegrees(-45.0F));
        }
        pose.scale(lie.size(), lie.size(), lie.size());
        ItemStackRenderState item = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(item, picture.stack, ItemDisplayContext.FIXED, level, null, 0);
        item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    private static void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch, false);
        }
    }

    /** What a hand with a catch in it holds else (the bait of the other hand) is put aside for the time: the catch is drawn here. */
    public static final class Look implements HandLook {
        @Override
        public boolean draws(InteractionHand hand, ItemStack stack) {
            return isHeldBy(hand);
        }

        @Override
        public void draw(WorldHand hand, ItemStack stack, PoseStack pose, SceneBuffers buffers, int light, float partialTick) {
        }
    }
}
