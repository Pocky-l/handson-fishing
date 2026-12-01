package com.pockyl.handson_fishing.client.rod;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.jetbrains.annotations.Nullable;

/** The quads of several part models put together as they are, with their tint indices moved into the rod's. */
final class QuadSet {
    private final List<BakedQuad> all = new ArrayList<>();

    /** Adds every quad of {@code model}; {@code tint} maps the part's own tint indices to the rod's (-1: not tinted). */
    QuadSet add(@Nullable Part model, IntUnaryOperator tint) {
        if (model == null) {
            return this;
        }
        for (BakedQuad quad : model.quads()) {
            all.add(retint(quad, tint));
        }
        return this;
    }

    /** Every quad. */
    List<BakedQuad> all() {
        return all;
    }

    private static BakedQuad retint(BakedQuad quad, IntUnaryOperator tint) {
        BakedQuad.MaterialInfo info = quad.materialInfo();
        int index = info.isTinted() ? tint.applyAsInt(info.tintIndex()) : -1;
        if (index == info.tintIndex()) {
            return quad;
        }
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(), quad.packedUV0(), quad.packedUV1(),
                quad.packedUV2(), quad.packedUV3(), quad.direction(), new BakedQuad.MaterialInfo(info.sprite(), info.layer(),
                info.itemRenderType(), info.itemGlintRenderType(), info.itemGlintSpecialRenderType(), index, info.shadeDirectionOverride(),
                info.lightEmission(), info.ambientOcclusion()), quad.bakedNormals(), quad.bakedColors());
    }

    /** A part that is not dyed: whatever tint its model asks for is dropped. */
    static int plain(int index) {
        return -1;
    }

    /** A dyed part of one colour: its tints 0-2 become the rod's {@code first}..{@code first + 2}. */
    static IntUnaryOperator colour(int first) {
        return index -> index >= 0 && index < 3 ? first + index : -1;
    }

    /** A part of two colours, as the float: its tints 0-2 go to {@code first}, 3-5 to {@code second}. */
    static IntUnaryOperator colours(int first, int second) {
        return index -> index >= 0 && index < 3 ? first + index : index >= 3 && index < 6 ? second + index - 3 : -1;
    }
}
