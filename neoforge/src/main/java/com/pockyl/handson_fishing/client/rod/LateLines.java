package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.FrameGraphSetupEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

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
@EventBusSubscriber(modid = HandsOnFishing.MOD_ID, value = Dist.CLIENT)
public final class LateLines {
    private static final Recorder RECORDER = new Recorder();
    private static final MultiBufferSource.BufferSource OWN = MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1024));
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

    /** The level is about to be drawn: always told, as the sky's stage is not (blindness, powder snow, a dimension without a sky). */
    @SubscribeEvent
    public static void onLevel(FrameGraphSetupEvent event) {
        if (WorldHands.isFirstEye() && RodTips.cameraPass() && !Hanging.shadowPass()) {
            float partialTick = event.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            HeldRod.beforeLevel(partialTick);
            HandCatch.beforeLevel(partialTick);
        }
    }

    @SubscribeEvent
    public static void onSky(RenderLevelStageEvent.AfterSky event) {
        if (count > 0) {
            // Recorded last frame and never drawn: this setup has no late stage.
            stageCame = false;
            count = 0;
        }
    }

    @SubscribeEvent
    public static void onParticles(RenderLevelStageEvent.AfterParticles event) {
        if (count == 0) {
            return;
        }
        VertexConsumer out = OWN.getBuffer(FishingRenderTypes.LINE);
        for (int i = 0; i < count; i++) {
            int color = data[i * 2];
            int light = data[i * 2 + 1];
            out.addVertex(places[i * 3], places[i * 3 + 1], places[i * 3 + 2])
                    .setColor(color >>> 24, color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF)
                    .setUv2(light & 0xFFFF, light >>> 16);
        }
        count = 0;
        // Our own buffer source: with Oculus the game's endBatch(type) does nothing.
        OWN.endBatch();
    }

    /**
     * Keeps the vertices written to it: position (camera-relative), colour, light. A vertex starts at {@code addVertex}; the
     * calls after it fill that last vertex in.
     */
    private static final class Recorder implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if ((count + 1) * 3 > places.length) {
                places = Arrays.copyOf(places, places.length * 2);
                data = Arrays.copyOf(data, data.length * 2);
            }
            places[count * 3] = x;
            places[count * 3 + 1] = y;
            places[count * 3 + 2] = z;
            data[count * 2] = 0xFFFFFFFF;
            data[count * 2 + 1] = 0;
            count++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            if (count > 0) {
                data[(count - 1) * 2] = r << 24 | g << 16 | b << 8 | a;
            }
            return this;
        }

        @Override
        public VertexConsumer setColor(int argb) {
            return setColor(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (count > 0) {
                data[(count - 1) * 2 + 1] = v << 16 | u & 0xFFFF;
            }
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }
}
