package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.client.vr.HeldRod;

import java.util.HashMap;
import java.util.Map;

/**
 * Where each cast rod's tip was last drawn, so that the line in the world leaves from the real tip, not from a guess at the
 * hand. A rod held in first person is drawn in a pass of its own, with its own field of view: its tip is kept as a point on the
 * screen and found again along the same line of sight in the world. A rod seen in the world is kept as an offset from its holder.
 * The two are kept apart, and which one a drawn rod gives is decided by who sees it, not by how it is drawn: the player's own
 * rod in first person is always kept on the screen, whether the game's hand draws it or a mod's (first-person animations
 * that draw the arms and the item themselves, in another display context, or the whole body in the world). A mod that draws
 * the angler from outside (a camera, a mirror, a preview) must not replace that tip.
 *
 * <p>A rod in a tracked hand (VR) needs none of this: where it lies is known before anything is drawn ({@link HeldRod}).
 */
public final class RodTips {
    /** Older than this, a tip is not trusted: its rod was not drawn lately (out of view, another mod's renderer). */
    private static final long FRESH_NANOS = 150_000_000L;
    /** The tips of rods held in first person, as points on the screen. */
    private static final Map<Integer, Tip> SCREEN_TIPS = new HashMap<>();
    /** The tips of rods drawn in the world, as offsets from their holders. */
    private static final Map<Integer, Tip> WORLD_TIPS = new HashMap<>();
    /** Where each angler's line left the tip in the camera's last pass, in the world. */
    private static final Map<Integer, Vec3> SEEN = new HashMap<>();
    /**
     * In VR, the turn of the view and the eye of the level pass being drawn: each eye draws the level and the hands from its own
     * place (the head's roll too), so tips are kept in the world through these, the same for both eyes.
     */
    private static final Matrix3f PASS_TURN = new Matrix3f();
    @Nullable
    private static Vec3 passEye;

    private RodTips() {
    }

    /** A level pass begins: {@code pose} is turned to its view. Kept only in VR. */
    static void levelPass(PoseStack pose, Camera camera) {
        if (!WorldHands.isVr()) {
            passEye = null;
            return;
        }
        PASS_TURN.set(pose.last().pose());
        passEye = camera.getPosition();
    }

    /** The VR eye of the pass being drawn, null without VR. */
    @Nullable
    private static Vec3 vrEye() {
        return passEye != null && WorldHands.isVr() ? passEye : null;
    }

    /** In VR the turn from the world's axes to the view of the eye being drawn, the head's roll in it; null without VR. */
    @Nullable
    static Quaternionf eyeTurn() {
        return vrEye() == null ? null : new Quaternionf().setFromNormalized(PASS_TURN);
    }

    private record Tip(long time, float screenX, float screenY, float distance, Vec3 offset) {
        boolean fresh() {
            return System.nanoTime() - time < FRESH_NANOS;
        }
    }

    /** Keeps the tip of a cast rod being drawn; {@code tip} is in the pose's own units. */
    static void record(@Nullable LivingEntity holder, ItemDisplayContext context, Matrix4f toView, Vector3f tip) {
        if (holder == null && context.firstPerson()) {
            // A mod that draws the hand's item another way never tells the holder: only the local player is drawn in first person.
            holder = Minecraft.getInstance().player;
        }
        if (holder == null || Hanging.shadowPass() || flat()) {
            // A shader's shadow pass draws the rod from the sun, a screen (the inventory's paper doll) flat: neither tip is where the
            // camera sees it.
            return;
        }
        Vector3f view = toView.transformPosition(tip, new Vector3f());
        Minecraft minecraft = Minecraft.getInstance();
        boolean ownFirstPerson = holder == minecraft.player && minecraft.options.getCameraType().isFirstPerson();
        if (!context.firstPerson() && !cameraPass()) {
            // Another mod's camera, mirror or screen in the world drawing the angler from where it stands.
            return;
        }
        Vec3 eye = vrEye();
        if (eye != null) {
            // In VR the hands are in the world, seen by each eye from its own place: a point on one eye's screen is beside the rod
            // in the other's, and the line was seen twice. The tip is kept in the world, the own rod's too.
            Vector3f world = new Matrix3f(PASS_TURN).transpose().transform(view);
            Vec3 at = holder.getPosition(minecraft.getFrameTime());
            WORLD_TIPS.put(holder.getId(), new Tip(System.nanoTime(), 0.0F, 0.0F, 0.0F, eye.add(world.x, world.y, world.z).subtract(at)));
            return;
        }
        if (context.firstPerson() || ownFirstPerson) {
            Vector4f clip = RenderSystem.getProjectionMatrix().transform(new Vector4f(view, 1.0F));
            if (clip.w > 1.0e-4F) {
                SCREEN_TIPS.put(holder.getId(), new Tip(System.nanoTime(), clip.x / clip.w, clip.y / clip.w, view.length(), Vec3.ZERO));
            }
            return;
        }
        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vector3f world = Hanging.worldToView(camera).conjugate().transform(view);
        Vec3 at = holder.getPosition(minecraft.getFrameTime());
        Vec3 offset = camera.getPosition().add(world.x, world.y, world.z).subtract(at);
        WORLD_TIPS.put(holder.getId(), new Tip(System.nanoTime(), 0.0F, 0.0F, 0.0F, offset));
    }

    /**
     * Whether the world is being drawn for the player's own camera: a mod's camera, mirror or monitor draws it again from another
     * one, and points kept from that pass are not where the player sees them.
     */
    public static boolean cameraPass() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getEntityRenderDispatcher().camera == minecraft.gameRenderer.getMainCamera();
    }

    /** Whether the projection now is flat (orthographic): a screen draws, not the camera. */
    private static boolean flat() {
        return Math.abs(RenderSystem.getProjectionMatrix().m23()) < 1.0e-6F;
    }

    /** Where the line of the rod {@code angler} fishes with leaves its tip, in the world. */
    public static Vec3 tip(Player angler, float partialTick) {
        HeldRod held = HeldRod.of(angler);
        if (held != null) {
            return held.tip();
        }
        if (Hanging.shadowPass()) {
            // The shadow pass's projection is the sun's: its line leaves where the camera's pass last found the tip.
            Vec3 seen = SEEN.get(angler.getId());
            if (seen != null) {
                return seen;
            }
        }
        Vec3 found = find(angler, partialTick);
        SEEN.put(angler.getId(), found);
        return found;
    }

    private static Vec3 find(Player angler, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.getMainCamera();
        boolean firstPerson = angler == minecraft.player && minecraft.options.getCameraType().isFirstPerson();
        if (firstPerson && vrEye() == null) {
            Tip tip = SCREEN_TIPS.get(angler.getId());
            Vector3f view = tip != null && tip.fresh() ? sightLine(tip.screenX, tip.screenY, tip.distance) : null;
            if (view != null) {
                Vector3f world = Hanging.worldToView(camera).conjugate().transform(view);
                return camera.getPosition().add(world.x, world.y, world.z);
            }
            return guess(angler, partialTick, true);
        }
        Tip tip = WORLD_TIPS.get(angler.getId());
        if (tip != null && tip.fresh()) {
            return angler.getPosition(partialTick).add(tip.offset);
        }
        return guess(angler, partialTick, false);
    }

    /**
     * The point {@code distance} from the eye that the current projection shows at this point of the screen (normalized device
     * coordinates), in view space. The ray is taken through the near plane and the middle depth, never the far plane: mods and
     * shader packs move it (to infinity, or squeezed past it for the hands), and a ray found through it was lost and the line fell
     * back to the guess. The whole projection is inverted, as 1.20.1 puts the view's bobbing into it.
     */
    @Nullable
    static Vector3f sightLine(float screenX, float screenY, float distance) {
        if (flat()) {
            return null;
        }
        Matrix4f unproject = new Matrix4f(RenderSystem.getProjectionMatrix()).invert();
        Vector4f near = unproject.transform(new Vector4f(screenX, screenY, -1.0F, 1.0F));
        Vector4f middle = unproject.transform(new Vector4f(screenX, screenY, 0.0F, 1.0F));
        if (Math.abs(middle.w) < 1.0e-8F) {
            return null;
        }
        Vector3f deep = new Vector3f(middle.x / middle.w, middle.y / middle.w, middle.z / middle.w);
        Vector3f ray = Math.abs(near.w) < 1.0e-8F ? deep : deep.sub(near.x / near.w, near.y / near.w, near.z / near.w, new Vector3f());
        if (ray.lengthSquared() < 1.0e-12F) {
            ray = deep;
        }
        return ray.lengthSquared() < 1.0e-12F || ray.z >= 0.0F ? null : ray.normalize(distance);
    }

    /** Vanilla's guess at the hand, for a rod whose tip was not drawn lately. */
    private static Vec3 guess(Player angler, float partialTick, boolean firstPerson) {
        Minecraft minecraft = Minecraft.getInstance();
        int side = angler.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        if (!angler.getMainHandItem().canPerformAction(ToolActions.FISHING_ROD_CAST)) {
            side = -side;
        }
        float swing = Mth.sin(Mth.sqrt(angler.getAttackAnim(partialTick)) * (float) Math.PI);
        Vec3 at = angler.getPosition(partialTick);
        if (firstPerson) {
            double scale = 960.0D / minecraft.options.fov().get();
            Vec3 point = minecraft.gameRenderer.getMainCamera().getNearPlane().getPointOnPlane(side * 0.525F, -0.1F)
                    .scale(scale).yRot(swing * 0.5F).xRot(-swing * 0.7F);
            return at.add(point).add(0.0D, angler.getEyeHeight(), 0.0D);
        }
        float body = Mth.lerp(partialTick, angler.yBodyRotO, angler.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(body);
        double cos = Mth.cos(body);
        double across = side * 0.35D;
        return new Vec3(at.x - cos * across - sin * 0.8D, at.y + angler.getEyeHeight() - 0.45D - (angler.isCrouching() ? 0.1875D : 0.0D),
                at.z - sin * across + cos * 0.8D);
    }

    /** Forgets every tip: a new world or a new level. */
    public static void clear() {
        SCREEN_TIPS.clear();
        WORLD_TIPS.clear();
        SEEN.clear();
    }

    /** The view-to-world rotation of a camera, for callers that keep view-space points. */
    static Quaternionf viewToWorld(Camera camera) {
        return Hanging.worldToView(camera).conjugate();
    }
}
