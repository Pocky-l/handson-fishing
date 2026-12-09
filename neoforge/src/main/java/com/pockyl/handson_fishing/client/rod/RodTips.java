package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Where each cast rod's tip was last drawn, so that the line in the world leaves from the real tip, not from a guess at the
 * hand. A rod held in first person is drawn in a pass of its own, with its own field of view: its tip is kept as a point on the
 * screen and found again along the same line of sight in the world. A rod seen in the world is kept as an offset from its holder.
 */
public final class RodTips {
    /** Older than this, a tip is not trusted: its rod was not drawn lately (out of view, another mod's renderer). */
    private static final long FRESH_NANOS = 150_000_000L;
    private static final Map<Integer, Tip> TIPS = new HashMap<>();
    /** Where each angler's line left the tip in the camera's last pass, in the world. */
    private static final Map<Integer, Vec3> SEEN = new HashMap<>();

    private RodTips() {
    }

    private record Tip(long time, boolean firstPerson, float screenX, float screenY, float distance, Vec3 offset) {
    }

    /** Keeps the tip of a cast rod being drawn; {@code tip} is in the pose's own units. */
    static void record(@Nullable LivingEntity holder, ItemDisplayContext context, Matrix4f toView, Vector3f tip) {
        if (holder == null || Hanging.shadowPass()) {
            // A shader's shadow pass draws the rod from the sun: its tip there is not where the camera sees it.
            return;
        }
        Vector3f view = toView.transformPosition(tip, new Vector3f());
        if (context.firstPerson()) {
            Vector4f clip = RenderSystem.getProjectionMatrix().transform(new Vector4f(Hanging.handToView(view), 1.0F));
            if (clip.w > 1.0e-4F) {
                TIPS.put(holder.getId(), new Tip(System.nanoTime(), true, clip.x / clip.w, clip.y / clip.w, view.length(), Vec3.ZERO));
            }
            return;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f world = Hanging.worldToView(camera).conjugate().transform(view);
        Vec3 at = holder.getPosition(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
        Vec3 offset = camera.getPosition().add(world.x, world.y, world.z).subtract(at);
        TIPS.put(holder.getId(), new Tip(System.nanoTime(), false, 0.0F, 0.0F, 0.0F, offset));
    }

    /** Where the line of the rod {@code angler} fishes with leaves its tip, in the world. */
    public static Vec3 tip(Player angler, float partialTick) {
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
        Tip tip = TIPS.get(angler.getId());
        if (tip != null && System.nanoTime() - tip.time < FRESH_NANOS && tip.firstPerson == firstPerson) {
            if (!firstPerson) {
                return angler.getPosition(partialTick).add(tip.offset);
            }
            Vector3f view = onSightLine(tip.screenX, tip.screenY, tip.distance);
            if (view != null) {
                Vector3f world = Hanging.worldToView(camera).conjugate().transform(view);
                return camera.getPosition().add(world.x, world.y, world.z);
            }
        }
        return guess(angler, partialTick, firstPerson);
    }

    /** The point {@code distance} from the eye that the world's projection shows at this point of the screen. */
    @Nullable
    private static Vector3f onSightLine(float screenX, float screenY, float distance) {
        Matrix4f unproject = new Matrix4f(RenderSystem.getProjectionMatrix()).invert();
        Vector4f near = unproject.transform(new Vector4f(screenX, screenY, -1.0F, 1.0F));
        Vector4f far = unproject.transform(new Vector4f(screenX, screenY, 1.0F, 1.0F));
        if (Math.abs(near.w) < 1.0e-8F || Math.abs(far.w) < 1.0e-8F) {
            return null;
        }
        Vector3f direction = new Vector3f(far.x / far.w, far.y / far.w, far.z / far.w)
                .sub(near.x / near.w, near.y / near.w, near.z / near.w);
        return direction.lengthSquared() < 1.0e-12F ? null : direction.normalize(distance);
    }

    /** Vanilla's guess at the hand, for a rod whose tip was not drawn lately. */
    private static Vec3 guess(Player angler, float partialTick, boolean firstPerson) {
        Minecraft minecraft = Minecraft.getInstance();
        int side = angler.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        if (!angler.getMainHandItem().canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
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
        TIPS.clear();
        SEEN.clear();
    }

    /** The view-to-world rotation of a camera, for callers that keep view-space points. */
    static Quaternionf viewToWorld(Camera camera) {
        return Hanging.worldToView(camera).conjugate();
    }
}
