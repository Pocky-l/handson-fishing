package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.vr.HandCatch;
import com.pockyl.handson_fishing.client.vr.HeldRod;

import java.util.Arrays;

/**
 * The cast line over the water, drawn late when a shader pack is on. A shader's water reflects what is on the screen when the
 * water is drawn, and a line a pixel wide came out of it as a row of scattered dots under the float. Drawn
 * after the water and the particles it is left out of the reflection, as a real line's would be too faint to see. The
 * tackle's renderer writes the line here in the entity pass (already in the camera's view); it is drawn with the same render
 * type at {@link RenderLevelStageEvent.Stage#AFTER_PARTICLES}. Should that stage never come, the lines are drawn in the
 * entity pass again from the next frame on. Without a shader pack nothing changes: the line is drawn with the entity.
 */
@Mod.EventBusSubscriber(modid = HandsOnFishing.MOD_ID, value = Dist.CLIENT)
public final class LateLines {
    private static final Recorder RECORDER = new Recorder();
    private static final MultiBufferSource.BufferSource OWN = MultiBufferSource.immediate(new BufferBuilder(1024));
    /** Each vertex: x, y, z (in view) here, its colour and light in {@link #data}. */
    private static float[] places = new float[3 * 256];
    private static int[] data = new int[2 * 256];
    private static int count;
    /** False once a frame went by without the late stage: lines are drawn with the entity again. */
    private static boolean stageCame = true;

    private LateLines() {
    }

    /** Whether the line over the water goes here this frame instead of to the entity's buffers. */
    static boolean active() {
        return stageCame && Hanging.shaderPack() && !Hanging.shadowPass();
    }

    /** Where a line drawn late is written. */
    static VertexConsumer consumer() {
        return RECORDER;
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            RodTips.levelPass(event.getPoseStack(), event.getCamera());
            if (WorldHands.isFirstEye() && RodTips.cameraPass() && !Hanging.shadowPass()) {
                HeldRod.beforeLevel(event.getPartialTick());
                HandCatch.beforeLevel(event.getPartialTick());
            }
            if (count > 0) {
                // Recorded last frame and never drawn: this setup has no late stage.
                stageCame = false;
                count = 0;
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || count == 0) {
            return;
        }
        VertexConsumer out = OWN.getBuffer(FishingRenderTypes.LINE);
        for (int i = 0; i < count; i++) {
            int color = data[i * 2];
            int light = data[i * 2 + 1];
            out.vertex(places[i * 3], places[i * 3 + 1], places[i * 3 + 2])
                    .color(color >>> 24, color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF)
                    .uv2(light & 0xFFFF, light >>> 16)
                    .endVertex();
        }
        count = 0;
        // Our own buffer source: with Oculus the game's endBatch(type) does nothing.
        OWN.endBatch();
    }

    /** Keeps the vertices written to it: position (already in view), colour, light. */
    private static final class Recorder implements VertexConsumer {
        private float x;
        private float y;
        private float z;
        private int color = 0xFFFFFFFF;
        private int light;

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            this.x = (float) x;
            this.y = (float) y;
            this.z = (float) z;
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            color = r << 24 | g << 16 | b << 8 | a;
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            light = v << 16 | u & 0xFFFF;
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
            if ((count + 1) * 3 > places.length) {
                places = Arrays.copyOf(places, places.length * 2);
                data = Arrays.copyOf(data, data.length * 2);
            }
            places[count * 3] = x;
            places[count * 3 + 1] = y;
            places[count * 3 + 2] = z;
            data[count * 2] = color;
            data[count * 2 + 1] = light;
            count++;
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }
}
