package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** The line's render type: flat coloured quads lit by the world's light, seen from both sides, as vanilla's leads. */
final class FishingRenderTypes extends RenderType {
    static final RenderType LINE = create("handson_fishing_line", DefaultVertexFormat.POSITION_COLOR_LIGHTMAP, VertexFormat.Mode.QUADS, 256,
            false, false, CompositeState.builder()
                    .setShaderState(RENDERTYPE_LEASH_SHADER)
                    .setTextureState(NO_TEXTURE)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .createCompositeState(false));

    private FishingRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize, boolean crumbling, boolean sort,
            Runnable setup, Runnable clear) {
        super(name, format, mode, bufferSize, crumbling, sort, setup, clear);
    }
}
