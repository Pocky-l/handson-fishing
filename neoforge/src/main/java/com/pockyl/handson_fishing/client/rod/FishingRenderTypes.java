package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * The line's render type: flat coloured quads lit by the world's light, seen from both sides, as vanilla's leads. 1.21.11 line:
 * vanilla's lead pipeline, drawn as quads instead of its strip.
 */
public final class FishingRenderTypes {
    static final RenderPipeline LINE_PIPELINE = RenderPipelines.LEASH.toBuilder()
            .withLocation(HandsOnFishing.id("pipeline/line"))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_LIGHTMAP)
            .withPrimitiveTopology(com.mojang.renderpearl.api.pipeline.PrimitiveTopology.QUADS)
            .build();
    static final RenderType LINE = RenderType.create("handson_fishing_line", RenderSetup.nonOitBuilder(LINE_PIPELINE).useLightmap().createRenderSetup());

    /** Plain white: the text type has no untextured one since Minecraft 26.3. */
    private static final Identifier WHITE = HandsOnFishing.id("textures/misc/white.png");

    private FishingRenderTypes() {
    }

    /** Flat coloured plates under text (a card, a slip): the text's own type over plain white, each corner with any place on it. */
    public static RenderType plate() {
        return RenderTypes.text(WHITE);
    }

    public static void registerPipelines(RegisterRenderPipelinesEvent event) {
        event.registerStaticPipeline(LINE_PIPELINE, RenderPassLayouts.COLOR_DEPTH);
    }
}
