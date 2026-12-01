package com.pockyl.handson_fishing.client.rod;

import java.util.List;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.TextureSlots;

/**
 * 1.21.11 line: one part model of the rod's look as it was baked (the 1.21.1 line's {@code BakedModel}): its quads in block units,
 * its display transforms and its particle sprite.
 */
record Part(List<BakedQuad> quads, ItemTransforms transforms, net.minecraft.client.resources.model.sprite.Material.Baked particle) {
    static Part bake(ResolvedModel model, ModelBaker baker) {
        TextureSlots slots = model.getTopTextureSlots();
        QuadCollection quads = model.bakeTopGeometry(slots, baker, BlockModelRotation.IDENTITY);
        return new Part(List.copyOf(quads.getAll()), model.getTopTransforms(), model.resolveParticleMaterial(slots, baker));
    }
}
