package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;

import com.pockyl.diegesis.api.client.SceneBuffers;

import java.util.function.Consumer;

/** 26.x line: where the rod's extras write their vertices, by render type (the game's buffer source is gone since 26.2). */
public interface RodBuffers {
    VertexConsumer getBuffer(RenderType type);

    /** A part model's quad, tinted {@code rgb}, into its own material's render type. */
    default void quad(PoseStack.Pose pose, BakedQuad quad, int rgb, int light, int overlay) {
        quad(pose, quad, rgb, false, light, overlay);
    }

    /** The same, with the glint over it for an enchanted rod's own ({@code foil}). */
    default void quad(PoseStack.Pose pose, BakedQuad quad, int rgb, boolean foil, int light, int overlay) {
        body(quad, foil, out -> put(out, pose, quad, ARGB.opaque(rgb), light, overlay));
    }

    /** Writes a quad of the rod itself, its corners one by one: with the glint over it when the rod is enchanted ({@code foil}). */
    default void body(BakedQuad quad, boolean foil, Consumer<VertexConsumer> writer) {
        writer.accept(getBuffer(quad.materialInfo().itemRenderType()));
        if (foil) {
            writer.accept(getBuffer(RenderTypes.glint()));
        }
    }

    /** The same of a part not on the rod yet, {@code alpha} (0 to 255) see-through: a scene keeps its type for after all that is solid. */
    default void ghost(PoseStack.Pose pose, BakedQuad quad, int alpha, int light, int overlay) {
        put(getBuffer(RenderTypes.itemTranslucent(quad.materialInfo().sprite().atlasLocation())), pose, quad, ARGB.color(alpha, 0xFFFFFF), light, overlay);
    }

    /** Text and what else the game only takes by submitting it: written here, at once. */
    default SubmitNodeCollector submits() {
        SceneBuffers into = this::getBuffer;
        return into.submits();
    }

    private static void put(VertexConsumer out, PoseStack.Pose pose, BakedQuad quad, int argb, int light, int overlay) {
        QuadInstance instance = new QuadInstance();
        instance.setColor(argb);
        instance.setLightCoords(light);
        instance.setOverlayCoords(overlay);
        out.putBakedQuad(pose, quad, instance);
    }
}
