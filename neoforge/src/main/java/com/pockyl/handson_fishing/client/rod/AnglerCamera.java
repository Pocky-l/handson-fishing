package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.tackle.TackleView;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

/**
 * The angler's own view, in first person, goes with the rod a little, so a cast and a fight are felt and not only seen: the head
 * follows the rod's swing back and its whip forward, the strike, a run and a head shake, lifts with the catch, and a strained line
 * sways the view slowly and draws it in a touch, as eyes fix on the float. The view never takes the rod's motion as it is: the
 * angles ride a soft spring toward a small share of it, so a whip of two ticks becomes a smooth nod with no jolt, and it settles
 * back as smoothly when the fishing ends. Only the camera's angles and field of view: where the player looks and aims never changes.
 * Scaled by vanilla's Distortion Effects (angles) and FOV Effects (field of view), so a player who turned those off gets none. In
 * VR, seated too, the view is the head's alone: nothing here moves it.
 */
@EventBusSubscriber(modid = HandsOnFishing.MOD_ID, value = Dist.CLIENT)
public final class AnglerCamera {
    /** 26.x line: whether the camera is working out the hands' field of view now ({@code mixin.client.CameraMixin}). */
    private static boolean hudPass;

    public static void hudPass(boolean hud) {
        hudPass = hud;
    }

    /** The share of the rod's own pitch, yaw and roll in the hand that the view follows; the roll kept small, as it unsettles. */
    private static final float FOLLOW_PITCH = 0.07F;
    private static final float FOLLOW_YAW = 0.07F;
    private static final float FOLLOW_ROLL = 0.03F;
    /** Degrees the view is drawn after a fish running across the line, with the rod: the same spring, a lean and never a turn. */
    private static final float SIDE_LOOK = 2.0F;
    /** The spring the view rides toward the rod: its natural frequency (per second; higher follows tighter) and damping (1: no overshoot). */
    private static final float STIFFNESS = 7.0F;
    private static final float DAMPING = 0.9F;
    /** The longest step the spring takes at once, seconds, and the longest frame it believes (a hitch is not a jolt). */
    private static final float STEP = 1.0F / 120.0F;
    private static final float MAX_FRAME = 0.1F;
    /** From this tension the view sways, at most this many degrees at the line's top; slow waves, never a shake. */
    private static final float SWAY_FROM = 0.5F;
    private static final float SWAY = 0.3F;
    /** The field of view is drawn in by this share at the line's top while a fish is played, eased over about this many seconds. */
    private static final float FOCUS = 0.04F;
    private static final float FOCUS_EASE = 0.6F;

    private static final Spring PITCH = new Spring();
    private static final Spring YAW = new Spring();
    private static final Spring ROLL = new Spring();
    private static long lastNanos = -1L;
    /** The tension the view follows, eased: the line's own jumps never pump the field of view. */
    private static float focus;
    private static long focusNanos = -1L;

    private AnglerCamera() {
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        float scale = minecraft.options.screenEffectScale().get().floatValue();
        if (minecraft.player == null || !minecraft.options.getCameraType().isFirstPerson() || scale <= 0.0F || WorldHands.isVr()) {
            reset();
            return;
        }
        float frame = frameSeconds();
        LocalPlayer player = firstPersonAngler();
        float partialTick = (float) event.getPartialTick();
        float pitch = 0.0F;
        float yaw = 0.0F;
        float roll = 0.0F;
        if (player != null) {
            CastMotion.HandPose pose = CastMotion.pose(player, partialTick);
            if (pose != null) {
                // The rod tipped back (up) lifts the eyes; tipped forward toward the water, they drop with it.
                pitch -= pose.pitch() * FOLLOW_PITCH;
                yaw += pose.yaw() * FOLLOW_YAW;
                roll += pose.roll() * FOLLOW_ROLL;
            }
            yaw += CastMotion.sideLean(player, partialTick) * SIDE_LOOK;
        }
        if (frame > 0.0F) {
            PITCH.step(pitch, frame);
            YAW.step(yaw, frame);
            ROLL.step(roll, frame);
        }
        float swayPitch = 0.0F;
        float swayYaw = 0.0F;
        TackleEntity tackle = player == null ? null : AnglerLink.of(player);
        if (tackle != null && tackle.state() == TackleState.FIGHT) {
            float tension = TackleView.of(tackle).tension(partialTick);
            if (tension > SWAY_FROM) {
                // The strain runs up the arms: a slow, uneven sway of the eyes held on the float, a second or so a wave.
                float load = (tension - SWAY_FROM) / (1.0F - SWAY_FROM);
                float time = player.tickCount + partialTick;
                float amount = SWAY * load * load;
                swayPitch = amount * (Mth.sin(time * 0.31F) * 0.6F + Mth.sin(time * 0.53F + 1.1F) * 0.4F);
                swayYaw = amount * 0.7F * (Mth.sin(time * 0.27F + 0.4F) * 0.6F + Mth.sin(time * 0.47F + 2.3F) * 0.4F);
            }
        }
        event.setPitch(event.getPitch() + (PITCH.value + swayPitch) * scale);
        event.setYaw(event.getYaw() + (YAW.value + swayYaw) * scale);
        event.setRoll(event.getRoll() + ROLL.value * scale);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (WorldHands.isVr()) {
            focus = 0.0F;
            focusNanos = -1L;
            return;
        }
        LocalPlayer player = firstPersonAngler();
        TackleEntity tackle = player == null ? null : AnglerLink.of(player);
        float target = tackle != null && tackle.state() == TackleState.FIGHT ? TackleView.of(tackle).tension((float) event.getPartialTick()) : 0.0F;
        long now = System.nanoTime();
        float frame = focusNanos < 0L ? 0.0F : Math.min(MAX_FRAME, (now - focusNanos) / 1.0E9F);
        focusNanos = Minecraft.getInstance().isPaused() ? -1L : now;
        focus += (target - focus) * (1.0F - (float) Math.exp(-frame / FOCUS_EASE));
        if (focus < 1.0E-3F && target <= 0.0F) {
            focus = 0.0F;
            return;
        }
        if (hudPass) {
            // The hand's own pass keeps its field of view: the rod stays where it is held.
            return;
        }
        float scale = Minecraft.getInstance().options.fovEffectScale().get().floatValue();
        event.setFOV((float) (event.getFOV() * (1.0D - FOCUS * focus * scale)));
    }

    /** Seconds since the view was last worked out, at most {@link #MAX_FRAME}; 0 on the first frame and while paused. */
    private static float frameSeconds() {
        long now = System.nanoTime();
        if (Minecraft.getInstance().isPaused()) {
            lastNanos = -1L;
            return 0.0F;
        }
        float frame = lastNanos < 0L ? 0.0F : Math.min(MAX_FRAME, (now - lastNanos) / 1.0E9F);
        lastNanos = now;
        return frame;
    }

    private static void reset() {
        PITCH.reset();
        YAW.reset();
        ROLL.reset();
        lastNanos = -1L;
    }

    /** The local player when they fish and look through their own eyes. */
    private static LocalPlayer firstPersonAngler() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || !minecraft.options.getCameraType().isFirstPerson() || minecraft.isPaused()) {
            return null;
        }
        return AnglerLink.fishing(player) || CastMotion.pose(player, 1.0F) != null ? player : null;
    }

    /** One angle on a damped spring toward where the rod would put it, stepped in small fixed slices of real time. */
    private static final class Spring {
        float value;
        float speed;

        void step(float target, float seconds) {
            float left = seconds;
            while (left > 1.0E-5F) {
                float dt = Math.min(STEP, left);
                float pull = STIFFNESS * STIFFNESS * (target - value) - 2.0F * DAMPING * STIFFNESS * speed;
                speed += pull * dt;
                value += speed * dt;
                left -= dt;
            }
        }

        void reset() {
            value = 0.0F;
            speed = 0.0F;
        }
    }
}
