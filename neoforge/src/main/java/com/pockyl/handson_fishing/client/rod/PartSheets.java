package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.21.11 line: the type a part's quads are drawn with, by the atlas their texture lies on. Item textures have an atlas of their
 * own (the rod's parts, a bread bait), block textures and what the mod adds to the block atlas (a worm bait's concrete, the
 * pufferfish float) stay on the block atlas; drawn with the other atlas bound, a part shows scraps of other textures.
 */
final class PartSheets {
    private PartSheets() {
    }

    static RenderType cutout(BakedQuad quad) {
        return cutout(quad.sprite().atlasLocation());
    }

    /** The block atlas gets the very type of {@code Sheets.cutoutBlockSheet()}: the game keeps one type per texture. */
    static RenderType cutout(Identifier atlas) {
        return RenderTypes.entityCutout(atlas);
    }

    /** The type a part not on the rod yet is drawn with, see-through: a scene keeps it for after all that is solid. */
    static RenderType translucent(BakedQuad quad) {
        return RenderTypes.itemEntityTranslucentCull(quad.sprite().atlasLocation());
    }

    /** {@code quads} split by the atlas each one's texture lies on, in the order the atlases first come. */
    static Map<Identifier, List<BakedQuad>> byAtlas(List<BakedQuad> quads) {
        Map<Identifier, List<BakedQuad>> split = new LinkedHashMap<>();
        for (BakedQuad quad : quads) {
            split.computeIfAbsent(quad.sprite().atlasLocation(), atlas -> new ArrayList<>()).add(quad);
        }
        split.replaceAll((atlas, list) -> List.copyOf(list));
        return Collections.unmodifiableMap(split);
    }
}
