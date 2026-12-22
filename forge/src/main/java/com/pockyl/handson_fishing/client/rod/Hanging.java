package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.client.vr.HeldRod;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.Ramp;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.rod.RodParts;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What hangs from a rod's tip while it is not cast: the line as a rope ({@link LineRope}) that follows the rod through the world,
 * the float at its end, the hook under the float and the bait on the hook, each a model in its own frame around its attach point.
 * In an inventory slot it hangs straight down the screen and keeps still.
 */
final class Hanging {
    /** How far a rod without a reel hangs its float when held: about down to the grip, the float at the hand. */
    static final float POLE_DROP = 18.0F;
    /** Lines this long or longer are made of more pieces, so they bend smoothly. */
    private static final float LONG_LINE = 10.0F;
    private static final int SHORT_SEGMENTS = 2;
    private static final int LONG_SEGMENTS = 4;
    /** Drawn pieces per rope piece on a long line: the bends read as a curve. */
    private static final int SMOOTHING = 3;
    private static final long FORGET_NANOS = 10_000_000_000L;

    /** The ropes of rods in hands, by holder and hand; of rods elsewhere (on the ground, in a frame, in a scene), by stack. */
    private static final Map<Long, Held> HELD = new HashMap<>();
    private static final Map<ItemStack, Held> LOOSE = new WeakHashMap<>();
    /** The quads of each hung model and crank, gathered once: they are drawn every frame. Weak: a resource reload bakes new models. */
    private static final Map<BakedModel, List<BakedQuad>> QUADS = new WeakHashMap<>();
    private static final Map<BakedModel, List<BakedQuad>> PLAIN_QUADS = new WeakHashMap<>();
    private static long lastSweep;

    private Hanging() {
    }

    private static final class Held {
        final int config;
        final LineRope rope;
        long used;
        long reelIn = -1L;

        Held(int config, LineRope rope) {
            this.config = config;
            this.rope = rope;
        }
    }

    /** The world's down as the view sees it: everything that hangs follows it, however the rod is turned. */
    static Vector3f downInView(Camera camera) {
        return worldToView(camera).transform(new Vector3f(0.0F, -1.0F, 0.0F));
    }

    /** The rotation from the world's axes to the view's, as the game turns the world for the camera; in VR that of the eye being drawn. */
    static Quaternionf worldToView(Camera camera) {
        Quaternionf eye = RodTips.eyeTurn();
        if (eye != null) {
            return eye;
        }
        return new Quaternionf().rotationX((float) Math.toRadians(camera.getXRot()))
                .rotateY((float) Math.toRadians(camera.getYRot() + 180.0F));
    }

    /**
     * The float under the tip, the hook under the float, the bait on the hook, and the line between them, all in the rod's model
     * pixels of {@code toView}. Without a float the hook hangs at the line's end; without either the line's end hangs free. A spoon
     * hangs at the line's end in place of all three. {@code eye}: what the models turn their faces to.
     */
    static void dangle(PoseStack pose, MultiBufferSource buffers, LineRibbon line, RodParts parts, @Nullable LivingEntity holder,
            ItemDisplayContext context, ItemStack stack, Matrix4f toView, Matrix4f toModel, Vector3f tip, Vector3f eye, int light,
            int overlay) {
        RodLibrary library = RodLibrary.current();
        // A spoon takes the line's end: the float, the hook and the bait wait unused in their slots, not drawn.
        boolean spoon = parts.spoon();
        BakedModel hook = spoon ? null : library.hook(parts.hook());
        boolean floats = !spoon && parts.bobber();
        float drop = holder != null && parts.reel() == null ? POLE_DROP : RodLayout.FLOAT_DROP;
        if (!floats && hook != null) {
            drop += RodLayout.HOOK_DROP;
        }
        float floatBottom = RodLayout.ATTACH - library.floatBottom(parts.floatKind());

        Vector3f[] path;
        Vector3f attach;
        Vector3f up;
        Vector3f bottom;
        Vector3f eyelet;
        Vector3f hookUp;
        if (context == ItemDisplayContext.GUI) {
            // The GUI's pose turns y over: its screen's down is +y there.
            Vector3f down = toModel.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f()).normalize();
            attach = new Vector3f(down).mul(drop).add(tip);
            path = new Vector3f[] {new Vector3f(tip), attach};
            up = new Vector3f(down).negate();
            bottom = new Vector3f(down).mul(floatBottom).add(attach);
            eyelet = floats ? new Vector3f(down).mul(RodLayout.HOOK_DROP).add(bottom) : attach;
            hookUp = up;
        } else {
            Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            Quaternionf toCameraView = worldToView(camera);
            Quaternionf fromCameraView = new Quaternionf(toCameraView).conjugate();
            float pixel = toView.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F)).length();
            Vector3f tipView = toView.transformPosition(tip, new Vector3f());
            Vector3f tipOffset = fromCameraView.transform(new Vector3f(tipView));
            Vec3 tipWorld = camera.getPosition().add(tipOffset.x, tipOffset.y, tipOffset.z);

            int segments = drop >= LONG_LINE ? LONG_SEGMENTS : SHORT_SEGMENTS;
            Held held = rope(holder, context, stack, segments, floats, hook != null);
            LineRope rope = held.rope;
            rope.lengths(drop * pixel, floatBottom * pixel, RodLayout.HOOK_DROP * pixel);
            long now = System.nanoTime();
            CastMotion.ReelIn reelIn = holder == null ? null : CastMotion.reelIn(holder);
            // The shadow pass's tip is seen from the sun: the rope keeps what the camera's pass made of it. In VR the second eye sees
            // what the first one did.
            boolean shadow = ShadowPass.active() || !WorldHands.isFirstEye();
            if (shadow) {
                // Drawn as it is.
            } else if (reelIn != null && held.reelIn != reelIn.tick()) {
                held.reelIn = reelIn.tick();
                // A tip in a real hand is before the face: the float comes in softly there, not thrown over the rod.
                boolean inHand = holder instanceof Player player && HeldRod.of(player) != null;
                rope.reelFrom(tipWorld, reelIn.from(), reelIn.speed(), inHand, now);
            } else {
                rope.follow(tipWorld, now);
            }
            if (holder != null && !shadow) {
                CastMotion.ropeEnd(holder, rope.end());
            }
            if (!shadow && (holder == null || holder == Minecraft.getInstance().player)) {
                // A part just put on in the rod's scene sets the tackle swinging sideways across the view.
                float push = SceneMotion.takeSwing();
                if (push > 0.0F) {
                    Vector3f left = camera.getLeftVector();
                    double speed = push * pixel;
                    rope.nudge(left.x() * speed, left.y() * speed, left.z() * speed);
                }
            }

            ToPose toPose = world -> {
                Vector3f offset = new Vector3f((float) (world.x - tipWorld.x), (float) (world.y - tipWorld.y), (float) (world.z - tipWorld.z));
                return toModel.transformPosition(toCameraView.transform(offset).add(tipView));
            };
            Vector3f[] points = new Vector3f[segments + 1];
            points[0] = new Vector3f(tip);
            for (int i = 1; i <= segments; i++) {
                points[i] = toPose.apply(rope.point(i));
            }
            path = segments > SHORT_SEGMENTS ? smooth(points) : points;
            attach = points[segments];
            Vec3 upWorld = rope.upAtEnd();
            up = toModel.transformDirection(toCameraView.transform(new Vector3f((float) upWorld.x, (float) upWorld.y, (float) upWorld.z)))
                    .normalize();
            bottom = new Vector3f(up).mul(-floatBottom).add(attach);
            if (floats && hook != null) {
                eyelet = toPose.apply(rope.hook());
                hookUp = new Vector3f(bottom).sub(eyelet);
                hookUp = hookUp.lengthSquared() < 1.0e-8F ? up : hookUp.normalize();
            } else {
                eyelet = attach;
                hookUp = up;
            }
        }

        // The whole line before the models: the line's buffer is the shared one, which asking for another type may close.
        line.path(path);
        if (floats && hook != null) {
            line.segment(bottom, eyelet);
        }
        VertexConsumer out = buffers.getBuffer(Sheets.cutoutBlockSheet());
        Ramp plain = DyeRamps.of(0xFFFFFF);
        if (floats) {
            draw(pose, out, library.floatModel(parts.floatKind()), attach, up, eye, DyeRamps.of(parts.bobberColor()),
                    DyeRamps.of(parts.floatBody()), light, overlay);
        }
        if (hook != null) {
            draw(pose, out, hook, eyelet, hookUp, eye, plain, plain, light, overlay);
            draw(pose, out, library.bait(parts.bait()), eyelet, hookUp, eye, plain, plain, light, overlay);
        }
        if (spoon) {
            draw(pose, out, library.spoon(parts.lure()), attach, up, eye, DyeRamps.of(parts.lureColor()), plain, light, overlay);
        }
    }

    private interface ToPose {
        Vector3f apply(Vec3 world);
    }

    private static long key(LivingEntity holder, ItemDisplayContext context) {
        return (long) holder.getId() * 32L + context.ordinal();
    }

    private static Held rope(@Nullable LivingEntity holder, ItemDisplayContext context, ItemStack stack, int segments, boolean floats,
            boolean hooked) {
        long now = System.nanoTime();
        if (now - lastSweep > FORGET_NANOS) {
            lastSweep = now;
            for (Iterator<Held> it = HELD.values().iterator(); it.hasNext();) {
                if (now - it.next().used > FORGET_NANOS) {
                    it.remove();
                }
            }
        }
        int config = segments * 4 + (floats ? 2 : 0) + (hooked ? 1 : 0);
        Held held = holder != null ? HELD.get(key(holder, context)) : LOOSE.get(stack);
        if (held == null || held.config != config) {
            held = new Held(config, new LineRope(segments, floats, hooked));
            if (holder != null) {
                HELD.put(key(holder, context), held);
            } else {
                LOOSE.put(stack, held);
            }
        }
        held.used = now;
        return held;
    }

    /** A curve through the rope's points (Catmull-Rom), the ends kept where they are. */
    private static Vector3f[] smooth(Vector3f[] points) {
        int pieces = points.length - 1;
        Vector3f[] curve = new Vector3f[pieces * SMOOTHING + 1];
        for (int i = 0; i < pieces; i++) {
            Vector3f before = points[Math.max(i - 1, 0)];
            Vector3f from = points[i];
            Vector3f to = points[i + 1];
            Vector3f after = points[Math.min(i + 2, pieces)];
            for (int j = 0; j < SMOOTHING; j++) {
                float t = (float) j / SMOOTHING;
                float t2 = t * t;
                float t3 = t2 * t;
                curve[i * SMOOTHING + j] = new Vector3f(
                        catmull(before.x, from.x, to.x, after.x, t, t2, t3),
                        catmull(before.y, from.y, to.y, after.y, t, t2, t3),
                        catmull(before.z, from.z, to.z, after.z, t, t2, t3));
            }
        }
        curve[curve.length - 1] = new Vector3f(points[pieces]);
        return curve;
    }

    private static float catmull(float p0, float p1, float p2, float p3, float t, float t2, float t3) {
        return 0.5F * (2.0F * p1 + (p2 - p0) * t + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * t2 + (3.0F * p1 - p0 - 3.0F * p2 + p3) * t3);
    }

    /**
     * Draws {@code model} with its attach point at {@code at}, its up along {@code up} and its front turned to {@code eye} about
     * that up; all in pixels of the pose. Tint indices 0-2 take the first ramp's tones, 3-5 the second's. Through
     * {@code putBulkData}, so a model's own baked light (a glowing antenna) stays.
     */
    static void draw(PoseStack pose, VertexConsumer out, @Nullable BakedModel model, Vector3f at, Vector3f up, Vector3f eye, Ramp first,
            Ramp second, int light, int overlay) {
        draw(pose, out, model, at, up, eye, 0.0F, first, second, light, overlay);
    }

    /** As {@link #draw}, rolled {@code roll} degrees about its up from facing the eye: a spoon wobbling as it is drawn in. */
    static void draw(PoseStack pose, VertexConsumer out, @Nullable BakedModel model, Vector3f at, Vector3f up, Vector3f eye, float roll,
            Ramp first, Ramp second, int light, int overlay) {
        if (model == null) {
            return;
        }
        Vector3f upward = new Vector3f(up).normalize();
        Vector3f front = new Vector3f(eye).sub(at);
        front.sub(new Vector3f(upward).mul(front.dot(upward)));
        if (front.lengthSquared() < 1.0e-6F) {
            front.set(Math.abs(upward.z) < 0.9F ? 0.0F : 1.0F, 0.0F, Math.abs(upward.z) < 0.9F ? 1.0F : 0.0F);
            front.sub(new Vector3f(upward).mul(front.dot(upward)));
        }
        front.normalize();
        Vector3f right = upward.cross(front, new Vector3f());
        Matrix3f basis = new Matrix3f(right.x, right.y, right.z, upward.x, upward.y, upward.z, front.x, front.y, front.z);
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(new Quaternionf().setFromNormalized(basis));
        if (roll != 0.0F) {
            pose.mulPose(new Quaternionf().rotationY(roll * Mth.DEG_TO_RAD));
        }
        pose.translate(-RodLayout.ATTACH, -RodLayout.ATTACH, -RodLayout.ATTACH);
        pose.scale(16.0F, 16.0F, 16.0F);
        for (BakedQuad quad : QUADS.computeIfAbsent(model, key -> new QuadSet().add(key, index -> index).all())) {
            int rgb = 0xFFFFFF;
            if (quad.isTinted()) {
                int index = quad.getTintIndex();
                rgb = index < 3 ? first.tone(index) : second.tone(Math.min(index - 3, 2));
            }
            float red = (rgb >> 16 & 0xFF) / 255.0F;
            float green = (rgb >> 8 & 0xFF) / 255.0F;
            float blue = (rgb & 0xFF) / 255.0F;
            out.putBulkData(pose.last(), quad, red, green, blue, light, overlay);
        }
        pose.popPose();
    }

    /** Where the crank turns, in the rod's pixels: its axle runs along x at this height and depth. */
    private static final float AXLE_Y = 10.0F;
    private static final float AXLE_Z = 4.0F;

    /** The reel's crank turned {@code degrees} about its axle, in the rod's model pixels. */
    static void crank(PoseStack pose, VertexConsumer out, @Nullable BakedModel crank, float degrees, int light, int overlay) {
        if (crank == null) {
            return;
        }
        pose.pushPose();
        pose.translate(0.0F, AXLE_Y, AXLE_Z);
        pose.mulPose(new Quaternionf().rotationX(degrees * Mth.DEG_TO_RAD));
        pose.translate(0.0F, -AXLE_Y, -AXLE_Z);
        pose.scale(16.0F, 16.0F, 16.0F);
        for (BakedQuad quad : PLAIN_QUADS.computeIfAbsent(crank, key -> new QuadSet().add(key, QuadSet::plain).all())) {
            out.putBulkData(pose.last(), quad, 1.0F, 1.0F, 1.0F, light, overlay);
        }
        pose.popPose();
    }

    /**
     * Whether a shader pack is drawing its shadows now: its view and projection are the sun's, so points kept from what is drawn
     * (the rod's tip, the hand, the fish on the screen) are kept only outside it.
     */
    static boolean shadowPass() {
        return ShadowPass.active();
    }

    /** Whether a shader pack (Oculus, Iris) draws the world now. */
    static boolean shaderPack() {
        return ShadowPass.packInUse();
    }

    /**
     * Whether a shader pack is drawing its shadows now (Oculus and Iris share the API): that pass sees the rod from the sun, so
     * the rope is drawn there but not moved.
     */
    private static final class ShadowPass {
        @Nullable
        private static final Object API;
        @Nullable
        private static final Method SHADOW;
        @Nullable
        private static final Method IN_USE;

        static {
            Object api = null;
            Method shadow = null;
            Method inUse = null;
            try {
                Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api = type.getMethod("getInstance").invoke(null);
                shadow = type.getMethod("isRenderingShadowPass");
                inUse = type.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException | LinkageError ignored) {
                api = null;
            }
            API = api;
            SHADOW = shadow;
            IN_USE = inUse;
        }

        static boolean packInUse() {
            if (API == null || IN_USE == null) {
                return false;
            }
            try {
                return (Boolean) IN_USE.invoke(API);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        static boolean active() {
            if (API == null || SHADOW == null) {
                return false;
            }
            try {
                return (Boolean) SHADOW.invoke(API);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
    }
}
