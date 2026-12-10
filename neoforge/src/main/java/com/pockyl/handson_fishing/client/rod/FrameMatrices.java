package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;

/**
 * 1.21.11 line: the frame's projections, kept as the game sets them ({@code mixin.client.GameRendererMixin}): the world's and the
 * hands'. The 1.21.1 line reads the one in use from {@code RenderSystem}; here only GPU buffers of them are kept there.
 */
public final class FrameMatrices {
    /** The hands' near and far planes, as the game's 3D HUD projection has them. */
    private static final float HAND_NEAR = 0.05F;
    private static final float HAND_FAR = 100.0F;
    private static final Matrix4f LEVEL = new Matrix4f();
    private static float handFov = 70.0F;
    /** Whether the world and the hands are being drawn for the camera; a screen (the inventory's paper doll) draws after. */
    private static boolean levelPass;

    private FrameMatrices() {
    }

    public static void level(Matrix4f projection) {
        LEVEL.set(projection);
    }

    public static void handFov(float fov) {
        handFov = fov;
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
        var window = Minecraft.getInstance().getWindow();
        float aspect = (float) window.getWidth() / Math.max(1, window.getHeight());
        return new Matrix4f().perspective(handFov * ((float) Math.PI / 180.0F), aspect, HAND_NEAR, HAND_FAR);
    }
}
