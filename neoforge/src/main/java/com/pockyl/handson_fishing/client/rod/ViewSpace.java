package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * From a pose's own space to the view's. Since Minecraft 1.21 the world's pose stack is no longer turned to the camera: what is
 * drawn in the world arrives relative to the camera with the world's axes, the camera's turn is in the model-view matrix. The
 * calculations of the line, the float and the tip work in the view's space, as on 1.20.1. The hands in first person are no
 * exception: their pose starts with the camera's turn undone and the model-view matrix turns it back. Only a slot in the
 * inventory is drawn straight on: its pose is the view's.
 */
final class ViewSpace {
    private ViewSpace() {
    }

    /** {@code pose} turned to the view; {@code view}: a pose that is the view's already (a GUI slot). */
    static Matrix4f toView(Matrix4fc pose, boolean view) {
        if (view) {
            return new Matrix4f(pose);
        }
        return new Matrix4f().rotation(Hanging.worldToView(Minecraft.getInstance().gameRenderer.getMainCamera())).mul(pose);
    }
}
