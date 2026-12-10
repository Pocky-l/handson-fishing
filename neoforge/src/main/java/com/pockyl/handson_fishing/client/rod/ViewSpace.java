package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * From a pose's own space to the view's. Since Minecraft 1.21 the world's pose stack is no longer turned to the camera: what is
 * drawn in the world arrives relative to the camera with the world's axes, the camera's turn is in the model-view matrix. On
 * 1.21.11 the hands are drawn so too (their pose turned back by the camera's turn, the model-view turning it again). The
 * calculations of the line, the float and the tip work in the view's space, as on 1.20.1. A slot in the inventory is drawn
 * straight on: its pose is the view's.
 * A shader pack's hand pass (Iris) draws them from a pose without the camera's turn undone: the camera's turn put on such a
 * pose threw the rod's tip behind the eye, and the line in first person left vanilla's guess at the hand as a broad band. There
 * the pose is turned by the pass's own model-view matrix. Not in the world: under a shader pack it is not the camera's turn
 * while entities are drawn.
 */
final class ViewSpace {
    private ViewSpace() {
    }

    /** {@code pose} turned to the view; {@code screen}: a GUI slot, already the view's. */
    static Matrix4f toView(Matrix4fc pose, boolean screen) {
        if (screen) {
            return new Matrix4f(pose);
        }
        if (ShaderHands.active()) {
            return new Matrix4f(RenderSystem.getModelViewStack()).mul(pose);
        }
        return new Matrix4f().rotation(Hanging.worldToView(Minecraft.getInstance().gameRenderer.getMainCamera())).mul(pose);
    }
}
