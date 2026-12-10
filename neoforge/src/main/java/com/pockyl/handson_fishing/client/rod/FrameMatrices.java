package com.pockyl.handson_fishing.client.rod;

import org.joml.Matrix4f;

/**
 * 1.21.11 line: the frame's projections, kept as the game sets them ({@code mixin.client.GameRendererMixin}): the world's and the
 * hands'. The 1.21.1 line reads the one in use from {@code RenderSystem}; here only GPU buffers of them are kept there.
 */
public final class FrameMatrices {
    private static final Matrix4f LEVEL = new Matrix4f();
    private static final Matrix4f HAND = new Matrix4f();
    /** Whether the world and the hands are being drawn for the camera; a screen (the inventory's paper doll) draws after. */
    private static boolean levelPass;

    private FrameMatrices() {
    }

    public static void level(Matrix4f projection) {
        LEVEL.set(projection);
    }

    public static void hand(Matrix4f projection) {
        HAND.set(projection);
    }

    public static void levelPass(boolean drawing) {
        levelPass = drawing;
    }

    /** Whether what is drawn now is the camera's world or hands, not a screen's picture of an entity. */
    static boolean levelPass() {
        return levelPass;
    }

    /** The world's projection of this frame. */
    static Matrix4f level() {
        return new Matrix4f(LEVEL);
    }

    /** The hands' projection of this frame. */
    static Matrix4f hand() {
        return new Matrix4f(HAND);
    }
}
