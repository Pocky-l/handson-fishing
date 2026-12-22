package com.pockyl.handson_fishing.client.station;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.NodeView;
import com.pockyl.diegesis.api.client.StationView;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.scene.Box;
import com.pockyl.diegesis.api.scene.Visual;
import com.pockyl.handson_fishing.client.rod.HandRig;
import com.pockyl.handson_fishing.client.rod.RodExtras;
import com.pockyl.handson_fishing.client.stats.StatsCard;
import com.pockyl.handson_fishing.client.vr.HeldRod;
import com.pockyl.handson_fishing.client.vr.RodFeel;
import com.pockyl.handson_fishing.hands.RodBench;
import com.pockyl.handson_fishing.hands.RodBench.Hung;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.rod.BlankMaterials;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.station.RodSlots;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The rod's scene while it lies in the tracked hand that holds the rod (VR): the rod stays where the hand has it, drawn as it was
 * ({@link HeldRod}), what hangs from its line hangs at the reel ({@link HandRig}) and the free hand takes parts off and puts them on.
 * One place at a time is there for that hand: with a part in the fist the one the part goes to, with an empty hand the nearest that
 * has something to take. The hand shut at the bare rod leaves the scene. What a part does as it goes on is {@link RodBehavior}'s as
 * on a flat screen.
 */
final class RodInHand {
    /** Metres beyond a part's edge at which the empty hand takes it, and at which a part let go goes to its place. */
    private static final float TAKES = 0.09F;
    private static final float LAYS = 0.13F;
    /** The same to the blank: anything that goes on may be let go right at the rod. */
    private static final float AT_BLANK = 0.09F;
    /** Metres from the blank within which a part in the fist shows in the stats what it would change. */
    private static final float WEIGHS = 0.45F;
    /** How big a place is, by its number, in the rod's pixels: the reel's drum, the line on it, hook, float, bait, spoon. */
    private static final float[] RADII = {3.0F, 3.0F, 1.5F, 2.2F, 1.2F, 2.5F};
    private static final float KNOT_RADIUS = 2.0F;
    /** Pixels under its tie the middle of what hangs there is. */
    private static final float HOOK_MIDDLE = 1.5F;
    private static final float FLOAT_MIDDLE = 2.0F;
    private static final float BAIT_MIDDLE = 2.3F;
    private static final float SPOON_MIDDLE = 3.5F;
    private static final Vector3fc DRUM = new Vector3f(RodGrip.AXIS, RodGrip.AXLE_Y, RodGrip.AXLE_Z);
    /** The see-through part's alpha when letting go would put it on. */
    static final int READY = 215;
    /** The light a rod is built by at least, as if the angler held a lamp to it. */
    private static final float LAMP = 9.0F;
    /** What flies home goes to the belly: metres under the head and before it; how big it is on the way. */
    private static final double BELLY_DOWN = 0.55D;
    private static final double BELLY_AHEAD = 0.2D;
    private static final float HOME_SIZE = 0.42F;
    /** The see-through parts; those of the rod itself lie where their models have them. */
    private static final String[] GHOSTS = {"reel_ghost", "reel_ghost_crank", "coil_ghost", "knot_ghost", "float_ghost", "hook_ghost", "lure_ghost"};
    private static final String[] NODES = {"reel", "line", "hook", "bobber", "bait", "lure"};
    /** Places on the rod the hands do not use: the reel is one place to them, and what a blank takes is let go at the rod. */
    private static final String[] UNUSED = {"reel_foot", "reel_crank", "blank"};

    private final InteractionHand rodHand;
    private final InteractionHand free;
    private final StatsCard card = new StatsCard();
    /** Each see-through part's alpha now, 0 to 255. */
    private final Map<String, Integer> ghosts = new LinkedHashMap<>();
    /** What the free hand holds to put on, as the whole stack it is of; empty when it holds nothing. */
    private ItemStack fist = ItemStack.EMPTY;
    /** The place the free hand is at, or -1; {@link #within}: near enough to take there or let go. */
    private int at = -1;
    private boolean within;
    @Nullable
    private Vector3f palm;

    RodInHand(InteractionHand rodHand) {
        this.rodHand = rodHand;
        this.free = rodHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** What the free hand holds to put on; empty when it holds nothing. */
    ItemStack fist() {
        return fist;
    }

    /** Whether what is in the fist goes on the rod when it is let go now. */
    boolean ready() {
        return within && !fist.isEmpty();
    }

    /** Once a frame: the rod as large as in the hand, its places where the parts are, the one the hand is at open. */
    void frame(StationView view, float dt) {
        view.node("rod_frame").ifPresent(frame -> frame.scaleTo(1.0F / RodBench.FRAME_SCALE, 0.0F));
        HeldRod rod = HeldRod.in(rodHand);
        boolean left = rod != null && rod.left();
        view.node("rod").ifPresent(node -> {
            // Mirrored across its own length in the left hand: half a turn about X and all three axes the other way.
            node.rotateTo(left ? 180.0F : 0.0F, 0.0F, 0.0F, 0.0F);
            node.scaleTo(left ? -1.0F : 1.0F, 0.0F);
            node.setTint(0x00FFFFFF);
            node.setPainter((pose, buffers, light) -> paint(view, pose, buffers, light));
        });
        look(view);
        ItemStack stack = view.heldStack();
        if (rod == null || stack.isEmpty()) {
            return;
        }
        Matrix4f toScene = RodBench.rodInScene(left);
        for (int place = 0; place < NODES.length; place++) {
            Vector3f middle = middle(rod, stack, place);
            seat(view, NODES[place], toScene, middle, radius(stack, place) + (fist.isEmpty() ? TAKES : LAYS) * rod.metre());
            enabled(view, NODES[place], place == at);
        }
        for (String node : UNUSED) {
            enabled(view, node, false);
        }
        // With a part at hand the rod itself is not in its way.
        enabled(view, "rod", at < 0);
        for (String ghost : GHOSTS) {
            view.node(ghost).filter(NodeView::isVisible).ifPresent(node -> node.setVisible(false));
        }
        card.frame(rod, stack, palm != null && RodBench.fromBlank(palm) <= WEIGHS * rod.metre() ? fist : ItemStack.EMPTY, dt);
    }

    /** What the free hand holds and which place it is at now. */
    void look(StationView view) {
        look(view, view.inFist(free));
    }

    private void look(StationView view, ItemStack inFist) {
        ItemStack rod = view.heldStack();
        HeldRod held = HeldRod.in(rodHand);
        WorldHand hand = WorldHands.hand(free).orElse(null);
        LocalPlayer player = Minecraft.getInstance().player;
        fist = whole(player, inFist);
        at = -1;
        within = false;
        palm = null;
        if (held == null || hand == null || rod.isEmpty()) {
            return;
        }
        palm = held.pixels(hand.position());
        // The main hand puts on its own hotbar stack too, by shutting where that goes.
        ItemStack hotbar = fist.isEmpty() ? hotbar(player) : ItemStack.EMPTY;
        Vector3fc[] places = new Vector3fc[NODES.length];
        float[] radii = new float[places.length];
        for (int place = 0; place < places.length; place++) {
            boolean there = fist.isEmpty() ? has(rod, place) || fits(rod, place, hotbar) : fits(rod, place, fist);
            places[place] = there ? middle(held, rod, place) : null;
            radii[place] = radius(rod, place);
        }
        at = RodBench.nearest(palm, places, radii, (fist.isEmpty() ? TAKES : LAYS) * held.metre());
        within = at >= 0;
        if (!within && !fist.isEmpty() && palm.y >= 0.0F && RodBench.fromBlank(palm) <= AT_BLANK * held.metre()) {
            at = RodBench.nearest(palm, places, radii, Float.MAX_VALUE);
            within = at >= 0 || RodBehavior.installs(rod, fist);
        }
    }

    /** The stack in the inventory a thing in the fist is of: a blank takes three of a material at once, the fist shows one. */
    private static ItemStack whole(@Nullable LocalPlayer player, ItemStack inFist) {
        ItemStack most = inFist;
        if (player != null && !inFist.isEmpty() && BlankMaterials.installedBy(inFist) != null) {
            for (ItemStack stack : player.getInventory().items) {
                if (ItemStack.isSameItemSameTags(stack, inFist) && stack.getCount() > most.getCount()) {
                    most = stack;
                }
            }
        }
        return most;
    }

    /** What the free hand holds in its hotbar slot: only the main hand has one. */
    private ItemStack hotbar(@Nullable LocalPlayer player) {
        return player == null || free != InteractionHand.MAIN_HAND ? ItemStack.EMPTY : player.getMainHandItem();
    }

    /** Whether the empty hand has something to take at a place. The line is taken before the reel it is wound on. */
    private static boolean has(ItemStack rod, int place) {
        boolean line = RodData.hasLine(rod);
        var tackle = RodSlots.tackle(rod);
        boolean rigged = line && !RodData.hasLure(rod);
        return switch (place) {
            case RodBehavior.REEL -> RodData.reelKind(rod) != null && !line;
            case RodBehavior.LINE -> line;
            case RodBehavior.HOOK -> rigged && !tackle.get(RodSlots.HOOK).isEmpty();
            case RodBehavior.BOBBER -> rigged && !tackle.get(RodSlots.BOBBER).isEmpty();
            case RodBehavior.BAIT -> rigged && !tackle.get(RodSlots.BAIT).isEmpty();
            default -> RodData.hasLure(rod);
        };
    }

    /** Whether a stack goes to a place: onto it, in exchange for what is there, or as a dye. */
    private static boolean fits(ItemStack rod, int place, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (RodBehavior.dyes(rod, NODES[place], stack) >= 0) {
            return true;
        }
        var tackle = RodSlots.tackle(rod);
        return switch (place) {
            case RodBehavior.REEL -> RodSlots.reel(rod).mayPlace(0, stack);
            case RodBehavior.LINE -> tackle.mayPlace(RodSlots.LINE, stack);
            case RodBehavior.HOOK -> tackle.mayPlace(RodSlots.HOOK, stack);
            case RodBehavior.BOBBER -> tackle.mayPlace(RodSlots.BOBBER, stack);
            case RodBehavior.BAIT -> tackle.mayPlace(RodSlots.BAIT, stack);
            default -> !RodData.hasLure(rod) && RodSlots.lure(rod).mayPlace(0, stack);
        };
    }

    private static float radius(ItemStack rod, int place) {
        return place == RodBehavior.LINE && RodData.reelKind(rod) == null ? KNOT_RADIUS : RADII[place];
    }

    /** The middle of a place in the rod's pixels. */
    private static Vector3f middle(HeldRod held, ItemStack rod, int place) {
        HandRig rig = held.rig();
        return switch (place) {
            case RodBehavior.REEL -> new Vector3f(DRUM);
            case RodBehavior.LINE -> RodData.reelKind(rod) == null ? rig.knot() : new Vector3f(DRUM);
            case RodBehavior.HOOK -> under(rig, Hung.HOOK, HOOK_MIDDLE);
            case RodBehavior.BOBBER -> under(rig, Hung.FLOAT, FLOAT_MIDDLE);
            case RodBehavior.BAIT -> under(rig, Hung.BAIT, BAIT_MIDDLE);
            default -> under(rig, Hung.SPOON, SPOON_MIDDLE);
        };
    }

    private static Vector3f under(HandRig rig, Hung hung, float below) {
        return rig.up(hung).mul(-below).add(rig.end(hung));
    }

    /** Puts a place's box round {@code middle} (the rod's pixels), big enough for a palm {@code radius} away to be in it. */
    private static void seat(StationView view, String name, Matrix4f toScene, Vector3f middle, float radius) {
        view.node(name).ifPresent(node -> {
            Box box = node.definition().collider().orElse(null);
            if (box == null) {
                return;
            }
            Vector3f half = new Vector3f(box.to()).sub(box.from()).mul(0.5F);
            Vector3f centre = new Vector3f(box.to()).add(box.from()).mul(0.5F);
            float size = radius / Math.min(half.x, Math.min(half.y, half.z));
            // The reel's and the line's boxes are the rod's own, turned and mirrored with it; the others are the scene's.
            boolean onRod = "reel".equals(name) || "line".equals(name);
            Vector3f place = onRod ? new Vector3f(middle).sub(RodBench.ANCHOR) : toScene.transformPosition(new Vector3f(middle));
            place.sub(centre.mul(size)).sub(node.definition().transform().pos());
            node.moveTo(place.x, place.y, place.z, 0.0F);
            node.scaleTo(size, 0.0F);
        });
    }

    private static void enabled(StationView view, String node, boolean on) {
        view.node(node).filter(found -> found.isEnabled() != on).ifPresent(found -> found.setEnabled(on));
    }

    /** The free hand shut. A part at it is the library's to take into the fist; at the bare rod the building is over. */
    boolean grip(StationView view, InteractionHand hand) {
        if (hand != free) {
            return false;
        }
        look(view);
        if (at >= 0 || RodBehavior.installs(view.heldStack(), hotbar(Minecraft.getInstance().player)) || !atRod(view)) {
            return false;
        }
        RodFeel.feel(hand, HandFeel.CLICK, 1.0F);
        RodFeel.feel(rodHand, HandFeel.TICK, 1.0F);
        DiegesisClient.closeHeld();
        return true;
    }

    boolean wants(StationView view, InteractionHand hand) {
        if (hand != free) {
            return false;
        }
        look(view);
        return at >= 0 || atRod(view);
    }

    private boolean atRod(StationView view) {
        HeldRod held = HeldRod.in(rodHand);
        return held != null && palm != null && RodBench.atRod(palm, RodData.reelKind(view.heldStack()) != null, held.metre());
    }

    /** The free hand let go of {@code stack}: near its place, or right at the rod, it goes on; a material is let go at the blank. */
    boolean letGo(StationView view, InteractionHand hand, ItemStack stack) {
        if (hand != free) {
            return false;
        }
        look(view, stack);
        return within && view.layFromHand(hand, at >= 0 ? NODES[at] : "blank", 1) > 0;
    }

    /** Sends a part that came off with another home to the inventory at the belly. */
    void home(StationView view, NodeView node, Item item, int place, float seconds) {
        HeldRod held = HeldRod.in(rodHand);
        if (held == null) {
            return;
        }
        Matrix4f toScene = RodBench.rodInScene(held.left());
        Vector3f from = toScene.transformPosition(middle(held, view.heldStack(), place));
        Vec3 belly = WorldHands.head().map(head -> {
            Vec3 ahead = head.forward().multiply(1.0D, 0.0D, 1.0D);
            double scale = WorldHands.scale();
            return head.position().add(0.0D, -BELLY_DOWN * scale, 0.0D)
                    .add(ahead.lengthSqr() < 1.0E-4D ? Vec3.ZERO : ahead.normalize().scale(BELLY_AHEAD * scale));
        }).orElse(held.palm());
        Vector3f to = toScene.transformPosition(held.pixels(belly));
        Vector3fc base = node.definition().transform().pos();
        node.setVisual(Visual.ofItem(item).asEmissive());
        node.moveTo(from.x - base.x(), from.y - base.y(), from.z - base.z(), 0.0F);
        node.scaleTo(HOME_SIZE, 0.0F);
        node.moveTo(to.x - base.x(), to.y - base.y(), to.z - base.z(), seconds);
        node.scaleTo(HOME_SIZE * 0.4F, seconds);
        node.setVisible(true);
    }

    /** The rod as the hand had it, the see-through parts and the stats; the pose is the {@code rod} node's. */
    private void paint(StationView view, PoseStack pose, MultiBufferSource buffers, int light) {
        LocalPlayer player = Minecraft.getInstance().player;
        HeldRod rod = HeldRod.in(rodHand);
        ItemStack stack = view.heldStack();
        if (player == null || rod == null || stack.isEmpty()) {
            return;
        }
        pose.pushPose();
        pose.translate(-RodBench.ANCHOR.x(), -RodBench.ANCHOR.y(), -RodBench.ANCHOR.z());
        Matrix3f normal = new Matrix3f(pose.last().pose());
        pose.last().normal().set(normal.scale(1.0F / normal.getColumn(1, new Vector3f()).length()));
        int lamp = Math.max(LightTexture.block(light), Math.round(LAMP * rod.rig().share()));
        MultiBufferSource solid = RodExtras.solid(buffers);
        RodExtras.inHand(stack, player, rodHand, pose, rod.left(), solid, LightTexture.pack(lamp, LightTexture.sky(light)), rod.bend(),
                rod.viewer(), rod.rig());
        HeldRod.drawn();
        ghosts.forEach((node, alpha) -> ghost(view, node, alpha, pose, rod, buffers));
        // From here in the world's axes, from the palm.
        pose.mulPoseMatrix(rod.toModel());
        card.draw(pose, buffers, rod);
        pose.popPose();
    }

    /** A see-through part is at {@code alpha} from now on. */
    void ghost(String node, int alpha) {
        ghosts.put(node, alpha);
    }

    private static void ghost(StationView view, String node, int alpha, PoseStack pose, HeldRod rod, MultiBufferSource buffers) {
        ResourceLocation model = alpha <= 0 ? null : view.node(node).flatMap(NodeView::visual).flatMap(Visual::model).orElse(null);
        if (model == null) {
            return;
        }
        HandRig rig = rod.rig();
        Vector3f from = switch (node) {
            case "knot_ghost" -> rig.knot();
            case "float_ghost" -> rig.end(Hung.FLOAT);
            case "hook_ghost" -> rig.end(Hung.HOOK);
            case "lure_ghost" -> rig.end(Hung.SPOON);
            default -> null;
        };
        Vector3f up = switch (node) {
            case "knot_ghost", "float_ghost" -> rig.up(Hung.FLOAT);
            case "hook_ghost" -> rig.up(Hung.HOOK);
            default -> rig.up(Hung.SPOON);
        };
        RodExtras.ghost(pose, rod.left(), buffers, model, from, from == null ? null : up, rod.viewer(), alpha);
    }
}
