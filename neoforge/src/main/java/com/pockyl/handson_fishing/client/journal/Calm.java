package com.pockyl.handson_fishing.client.journal;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Keeps the open journal nearly still while it is read. The library lets any book that hangs in the air bob, sway about two axes and
 * lift the corner that sizes it; that much of it is taken back here from what it asks of the book's node. Its clock is followed step for
 * step: it moves the node once for each step of it.
 */
public final class Calm {
    /** The library's own motion: how far it bobs, book pixels, how far it sways about the page's width and upright, degrees; how fast. */
    static final float BOB = 0.14F;
    static final float SWAY_X = 1.2F;
    static final float SWAY_Y = 1.5F;
    static final float BOB_SPEED = 1.3F;
    static final float SWAY_X_SPEED = 0.9F;
    static final float SWAY_Y_SPEED = 0.7F;
    /** What is left of it: a slight breath, a fourteenth; of the corner's lift (5 degrees) two fifths, enough to say it can be taken. */
    static final float BREATH = 0.07F;
    static final float LIFT = 0.4F;
    /** A book this near its own place (scene pixels) was not moved by the player, so all of its turn is sway and lift. */
    private static final float HOME = 1.0E-3F;

    private float clock;
    private float step;
    private boolean home;

    /** Before the library's frame: the time it is given. */
    public void step(float deltaSeconds) {
        step = deltaSeconds;
    }

    /** The height it moves the node to, with the breath left in it. */
    public float height(float x, float y, float z) {
        clock += step;
        step = 0.0F;
        float bob = (float) Math.sin(clock * BOB_SPEED) * BOB;
        home = Math.abs(x) < HOME && Math.abs(y - bob) < HOME && Math.abs(z) < HOME;
        return y - bob * (1.0F - BREATH);
    }

    /** The turn it gives the node (degrees, as a node takes them), calmed; {@link #height} comes first. */
    public Vector3f turn(float x, float y, float z) {
        Quaternionf still = turned(x, y, z).mul(sway(1.0F).conjugate());
        if (home) {
            still = new Quaternionf().slerp(still, LIFT);
        }
        return still.mul(sway(BREATH)).getEulerAnglesYXZ(new Vector3f()).mul((float) Math.toDegrees(1.0));
    }

    private Quaternionf sway(float share) {
        return turned((float) Math.sin(clock * SWAY_X_SPEED) * SWAY_X * share, (float) Math.cos(clock * SWAY_Y_SPEED) * SWAY_Y * share, 0.0F);
    }

    /** Degrees about x, y and z, applied y, x, z: how the library turns a node. */
    private static Quaternionf turned(float x, float y, float z) {
        return new Quaternionf().rotationYXZ((float) Math.toRadians(y), (float) Math.toRadians(x), (float) Math.toRadians(z));
    }
}
