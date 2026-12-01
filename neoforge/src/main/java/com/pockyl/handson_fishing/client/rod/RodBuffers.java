package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;

/** 26.x line: where the rod's extras write their vertices, by render type (the game's buffer source is gone since 26.2). */
public interface RodBuffers {
    VertexConsumer getBuffer(RenderType type);

    /** A part model's quad, tinted {@code rgb}, into its own material's render type. */
    default void quad(PoseStack.Pose pose, BakedQuad quad, int rgb, int light, int overlay) {
        QuadInstance instance = new QuadInstance();
        instance.setColor(ARGB.opaque(rgb));
        instance.setLightCoords(light);
        instance.setOverlayCoords(overlay);
        getBuffer(quad.materialInfo().itemRenderType()).putBakedQuad(pose, quad, instance);
    }
}
