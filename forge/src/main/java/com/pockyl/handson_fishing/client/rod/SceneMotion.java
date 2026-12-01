package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.tackle.AnglerLink;

/**
 * Short motions the rod's held scene plays on the rod itself, never by the player's hand (winding by hand would tire anyone
 * who builds a few rods): a line wound onto the reel, the crank flicked round when a reel goes on, and a
 * push for the hanging tackle when a float, hook or bait goes on, or a rod is taken in hand. Only the local player's rod and a
 * rod with no holder (the scene's) follow them.
 */
public final class SceneMotion {
    /** A line wound on: the crank's turns and seconds, quick at first and slowing to a stop. */
    private static final float WIND_TURNS = 3.0F;
    private static final float WIND_TIME = 1.0F;
    /** A reel put on: one quick turn of the crank, as a hand tries it. */
    private static final float FLICK_TURNS = 1.0F;
    private static final float FLICK_TIME = 0.4F;

    /** A line taken off a reel: the crank spins back, quicker than winding. */
    private static final float UNWIND_TURNS = -2.0F;
    private static final float UNWIND_TIME = 0.45F;

    private static long startNanos;
    private static float seconds;
    private static float degrees;
    /** A push waiting for the hanging tackle, in the rod's pixels a second; 0 when none. */
    private static float swing;

    /** The push the hanging tackle gets as a rod is taken in hand, in rod pixels a second. */
    private static final float TAKE_OUT = 10.0F;
    /** The main hand's item at the last tick, to tell a rod just taken in hand. */
    private static net.minecraft.world.item.Item lastHeld;

    private SceneMotion() {
    }

    /** A rod taken in hand from the hotbar: what hangs from its tip swings up with it and settles. */
    public static void onTick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        var player = Minecraft.getInstance().player;
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || player == null) {
            return;
        }
        net.minecraft.world.item.Item held = player.getMainHandItem().getItem();
        if (held != lastHeld && held instanceof com.pockyl.handson_fishing.rod.RodItem && !AnglerLink.fishing(player)) {
            swing(TAKE_OUT);
        }
        lastHeld = held;
    }

    /** The crank winds a new line onto the reel. */
    public static void wind() {
        start(WIND_TIME, WIND_TURNS * 360.0F);
    }

    /** The crank spins back as a line runs off the reel. */
    public static void unwind() {
        start(UNWIND_TIME, UNWIND_TURNS * 360.0F);
    }

    /** The crank turns round once, a new reel tried. */
    public static void flick() {
        start(FLICK_TIME, FLICK_TURNS * 360.0F);
    }

    /** The hanging tackle swings out by {@code pixelsPerSecond} and settles by itself. */
    public static void swing(float pixelsPerSecond) {
        swing = Math.max(swing, pixelsPerSecond);
    }

    private static void start(float time, float total) {
        startNanos = System.nanoTime();
        seconds = time;
        degrees = total;
    }

    /** The crank's turn now for a rod held by {@code holder} when it is ours to give; NaN when the rod's own motion rules. */
    static float crankFor(@Nullable LivingEntity holder) {
        return holder == null || holder == Minecraft.getInstance().player ? crankDegrees() : Float.NaN;
    }

    /** The crank's turn now, in degrees about its axle, eased out to a stop; NaN when no motion runs. */
    public static float crankDegrees() {
        if (seconds <= 0.0F) {
            return Float.NaN;
        }
        float t = (System.nanoTime() - startNanos) / 1.0e9F / seconds;
        if (t >= 1.0F) {
            seconds = 0.0F;
            return Float.NaN;
        }
        float left = 1.0F - t;
        return (1.0F - left * left) * degrees;
    }

    /** The push waiting for the hanging tackle, taken once; 0 when none. */
    static float takeSwing() {
        float push = swing;
        swing = 0.0F;
        return push;
    }
}
