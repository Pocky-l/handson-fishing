package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.motion.FirstPersonHands;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.tackle.TackleView;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

/**
 * Taking the landed catch off the hook. After it has hung a moment the angler's free hand comes up from below, takes the fish,
 * gives it a little tug that frees it from the hook, and carries it down out of view into the inventory; the float, its weight
 * gone, jumps on the line. In first person the free arm is drawn by this class (in the hands' pass) and the fish, drawn in the
 * world, follows the hand on the screen; seen by anyone else, or with the hands hidden, the catch just goes to the angler.
 */
@Mod.EventBusSubscriber(modid = HandsOnFishing.MOD_ID, value = Dist.CLIENT)
public final class Unhook {
    /** Shares of the unhooking: the hand reaches the fish, holds it and tugs, the fish comes off, the hand puts it away. */
    static final float REACH = 0.38F;
    static final float POP = 0.56F;
    /** Where the fist is on the arm model, in its own frame (blocks): the end of the arm, a little in from the tip. */
    private static final float GRIP_Y = 0.69F;
    private static final float GRIP_X = 0.375F;
    private static final float SHOULDER_Y = 0.0F;
    /** Blocks the hand pulls the fish down to free the hook. */
    private static final float TUG = 0.04F;
    /** Where the hand comes from and goes to, from its own rest place (view space, blocks): below the view. */
    private static final Vector3f FROM = new Vector3f(0.05F, -0.45F, 0.05F);
    private static final Vector3f AWAY = new Vector3f(0.0F, -0.55F, 0.12F);
    /** How long a seen point stays good (a frame or two). */
    private static final long FRESH_NANOS = 150_000_000L;

    // What the world's pass saw of the fish, and the hands' pass of the hand: points on the screen, for the other pass.
    private static float fishX;
    private static float fishY;
    private static long fishSeen;
    private static float gripX;
    private static float gripY;
    private static long gripSeen;
    /** Where the camera's pass last put the fish in the hand, in the world; for a shader's shadow pass. */
    @Nullable
    private static Vec3 held;
    /** Where the hand took the fish, from its rest (view space), kept from the moment it pops off so the carry does not chase it. */
    @Nullable
    private static Vector3f tookAt;
    private static int poppedId = -1;

    /** Whether this Diegesis shares the hands with other mods (from 1.0.0-beta.33; the mod works with older ones). */
    private static boolean sharesHands;

    private Unhook() {
    }

    /** Takes the free hand for the unhooking from a mod that draws the hands or the player's own body in the first person. */
    public static void shareHands() {
        try {
            FirstPersonHands.take(HandsOnFishing.MOD_ID + "/unhook", hand -> hand == InteractionHand.OFF_HAND && takesHand());
            sharesHands = true;
        } catch (LinkageError e) {
            sharesHands = false;
        }
    }

    private static boolean takesHand() {
        Minecraft minecraft = Minecraft.getInstance();
        TackleEntity bobber = minecraft.player == null ? null : AnglerLink.of(minecraft.player);
        return bobber != null && ownHand(minecraft.player) && progress(bobber, 0.0F) >= 0.0F;
    }

    /**
     * How far the unhooking of {@code bobber} has come, 0 to 1; below 0 while the catch still just hangs, as it does all the time it
     * waits for a tracked hand (VR).
     */
    public static float progress(TackleEntity bobber, float partialTick) {
        if (bobber.state() != TackleState.LIFT || bobber.waits()) {
            return -1.0F;
        }
        float age = TackleView.of(bobber).liftAge() + partialTick - Catch.liftTicks(bobber.pole()) - bobber.hang();
        return Math.min(1.0F, age / Catch.UNHOOK);
    }

    /**
     * Whether the angler's own hand is drawn taking the catch on this screen: their own rod, first person, hands shown. Never in
     * VR, seated too: the game's own arm is not drawn there.
     */
    static boolean ownHand(Player angler) {
        Minecraft minecraft = Minecraft.getInstance();
        return angler == minecraft.player && minecraft.options.getCameraType().isFirstPerson() && !minecraft.options.hideGui
                && !WorldHands.isVr();
    }

    /** The world's pass saw the fish's body here on the screen (normalized device coordinates): the hand reaches for it. */
    static void fishAt(Matrix4f toView, Vec3 local) {
        if (Hanging.shadowPass() || !RodTips.cameraPass()) {
            // Seen from the sun there, or by another mod's camera: not where the fish is on the screen.
            return;
        }
        Vector4f clip = RenderSystem.getProjectionMatrix().transform(toView.transform(new Vector4f((float) local.x, (float) local.y,
                (float) local.z, 1.0F)));
        if (clip.w > 1.0E-4F) {
            fishX = clip.x / clip.w;
            fishY = clip.y / clip.w;
            fishSeen = System.nanoTime();
        }
    }

    /**
     * Where the angler's hand holds the fish now, in the world, {@code distance} from the eyes along the hand's line of sight, so the
     * fish drawn in the world sits in the hand on the screen; null when the hand was not drawn lately.
     */
    @Nullable
    static Vec3 heldAt(double distance) {
        if (Hanging.shadowPass()) {
            // The shadow pass's projection is the sun's: the fish stays where the camera's pass put it.
            return held;
        }
        held = null;
        if (System.nanoTime() - gripSeen > FRESH_NANOS) {
            return null;
        }
        Vector3f view = RodTips.sightLine(gripX, gripY, (float) distance);
        if (view == null) {
            return null;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f world = RodTips.viewToWorld(camera).transform(view);
        held = camera.getPosition().add(world.x, world.y, world.z);
        return held;
    }

    /** Once per unhooking, as the fish comes off: true, so the caller can let the float jump and the cue sound. */
    public static boolean pops(TackleEntity bobber, float progress) {
        if (progress < POP || poppedId == bobber.getId()) {
            return false;
        }
        poppedId = bobber.getId();
        return true;
    }

    /**
     * The free hand in first person while it takes the catch off the hook: drawn here in place of the off hand's own. Last, so a
     * mod that takes the hands away altogether is not given one back.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        AbstractClientPlayer player = minecraft.player;
        TackleEntity bobber = AnglerLink.of(player);
        if (event.getHand() != InteractionHand.OFF_HAND || player == null || bobber == null || !ownHand(player)) {
            if (minecraft.player != null && !AnglerLink.fishing(minecraft.player)) {
                tookAt = null;
            }
            return;
        }
        float u = progress(bobber, event.getPartialTick());
        if (u < 0.0F) {
            tookAt = null;
            return;
        }
        if (sharesHands && !FirstPersonHands.mayDraw(InteractionHand.OFF_HAND)) {
            return;
        }
        // The free hand is busy: whatever it held (the bait) is put aside for the moment.
        event.setCanceled(true);
        if (ShaderHands.translucentPass()) {
            // A shader pack draws the hands twice, the solid ones first: the bare arm is drawn there, once.
            return;
        }
        HumanoidArm arm = player.getMainArm().getOpposite();
        drawArm(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), player, arm, u);
    }

    private static void drawArm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, HumanoidArm arm, float u) {
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        Matrix4f rest = armRest(side);
        // The model's left arm stands at +x, its right at -x: the fist at the arm's far end, the shoulder at its near one.
        Vector3f grip = new Vector3f(-side * GRIP_X, GRIP_Y, 0.0F);
        Vector3f shoulder = new Vector3f(-side * GRIP_X, SHOULDER_Y, 0.0F);
        Matrix4f outer = new Matrix4f(pose.last().pose());
        Matrix4f toLocal = new Matrix4f(outer).invert();
        // In the pose's own frame (the view's bobbing may turn it): the fist and the shoulder at rest.
        Vector3f fistRest = rest.transformPosition(new Vector3f(grip));
        Vector3f shoulderRest = rest.transformPosition(new Vector3f(shoulder));
        float depth = outer.transformPosition(new Vector3f(fistRest)).length();

        // The fish on the screen, at the fist's depth: where the fist has to go.
        Vector3f fish = null;
        if (System.nanoTime() - fishSeen < FRESH_NANOS) {
            Vector3f seen = RodTips.sightLine(fishX, fishY, depth);
            if (seen != null) {
                fish = toLocal.transformPosition(seen);
            }
        }
        if (u >= POP && tookAt == null) {
            tookAt = fish != null ? new Vector3f(fish) : new Vector3f(fistRest);
        }
        Vector3f reach = tookAt != null ? new Vector3f(tookAt) : fish != null ? fish : new Vector3f(fistRest);
        Vector3f from = new Vector3f(fistRest).add(toLocal.transformDirection(new Vector3f(FROM)));
        Vector3f away = new Vector3f(fistRest).add(toLocal.transformDirection(new Vector3f(AWAY)));
        Vector3f target;
        float wrist = 0.0F;
        if (u < REACH) {
            target = new Vector3f(from).lerp(reach, easeOut(u / REACH));
        } else if (u < POP) {
            // Holding it: a small tug down that frees the hook, then a little back up.
            float t = (u - REACH) / (POP - REACH);
            target = new Vector3f(reach).add(toLocal.transformDirection(new Vector3f(0.0F, -TUG * Mth.sin(Mth.PI * t), 0.0F)));
            wrist = 12.0F * Mth.sin(Mth.PI * t);
        } else {
            target = new Vector3f(reach).lerp(away, easeInOut((u - POP) / (1.0F - POP)));
            wrist = -18.0F * easeInOut((u - POP) / (1.0F - POP));
        }
        // The arm turns at the shoulder to point the fist at the target, and reaches out (or draws in) along itself for the rest.
        Vector3f was = new Vector3f(fistRest).sub(shoulderRest);
        Vector3f to = new Vector3f(target).sub(shoulderRest);
        Matrix4f aim = new Matrix4f();
        if (was.lengthSquared() > 1.0E-6F && to.lengthSquared() > 1.0E-6F) {
            float stretch = Mth.clamp(to.length() - was.length(), -0.3F, 0.5F);
            Vector3f along = new Vector3f(to).normalize();
            aim.translate(new Vector3f(shoulderRest).add(along.mul(stretch)))
                    .rotate(new Quaternionf().rotationTo(new Vector3f(was).normalize(), new Vector3f(to).normalize()))
                    .translate(new Vector3f(shoulderRest).negate());
        }
        pose.pushPose();
        pose.mulPoseMatrix(aim);
        pose.mulPoseMatrix(rest);
        pose.mulPose(Axis.YP.rotationDegrees(side * wrist));
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(pose, buffers, light, player);
        } else {
            renderer.renderLeftHand(pose, buffers, light, player);
        }
        Vector3f fist = pose.last().pose().transformPosition(new Vector3f(grip));
        pose.popPose();
        Vector4f clip = RenderSystem.getProjectionMatrix().transform(new Vector4f(fist, 1.0F));
        if (clip.w > 1.0E-4F) {
            gripX = clip.x / clip.w;
            gripY = clip.y / clip.w;
            gripSeen = System.nanoTime();
        }
    }

    /** The bare arm's place in first person, as the game holds an empty hand ready (its arm pose without a swing). */
    private static Matrix4f armRest(float side) {
        Matrix4f rest = new Matrix4f();
        rest.translate(side * 0.64000005F, -0.6F, -0.71999997F);
        rest.rotate(Axis.YP.rotationDegrees(side * 45.0F));
        rest.translate(side * -1.0F, 3.6F, 3.5F);
        rest.rotate(Axis.ZP.rotationDegrees(side * 120.0F));
        rest.rotate(Axis.XP.rotationDegrees(200.0F));
        rest.rotate(Axis.YP.rotationDegrees(side * -135.0F));
        rest.translate(side * 5.6F, 0.0F, 0.0F);
        return rest;
    }

    /** Oculus' (Iris') hand passes, by reflection: absent without it, and then never a translucent pass. */
    private static final class ShaderHands {
        @Nullable
        private static final Object RENDERER;
        @Nullable
        private static final java.lang.reflect.Method ACTIVE;
        @Nullable
        private static final java.lang.reflect.Method SOLID;

        static {
            Object renderer = null;
            java.lang.reflect.Method active = null;
            java.lang.reflect.Method solid = null;
            try {
                Class<?> type = Class.forName("net.irisshaders.iris.pathways.HandRenderer");
                renderer = type.getField("INSTANCE").get(null);
                active = type.getMethod("isActive");
                solid = type.getMethod("isRenderingSolid");
            } catch (ReflectiveOperationException | LinkageError ignored) {
                renderer = null;
            }
            RENDERER = renderer;
            ACTIVE = active;
            SOLID = solid;
        }

        static boolean translucentPass() {
            if (RENDERER == null || ACTIVE == null || SOLID == null) {
                return false;
            }
            try {
                return (Boolean) ACTIVE.invoke(RENDERER) && !(Boolean) SOLID.invoke(RENDERER);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
    }

    private static float easeOut(float t) {
        float inverse = 1.0F - t;
        return 1.0F - inverse * inverse * inverse;
    }

    private static float easeInOut(float t) {
        return t * t * (3.0F - 2.0F * t);
    }
}
