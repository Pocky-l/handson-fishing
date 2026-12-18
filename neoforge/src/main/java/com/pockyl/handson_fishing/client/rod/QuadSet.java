package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/** The quads of several part models put together as they are, by side, with their tint indices moved into the rod's. */
final class QuadSet {
    private static final Direction[] SIDES = Direction.values();

    private final List<BakedQuad> general = new ArrayList<>();
    @SuppressWarnings("unchecked")
    private final List<BakedQuad>[] sided = new List[SIDES.length];

    QuadSet() {
        for (int i = 0; i < SIDES.length; i++) {
            sided[i] = new ArrayList<>();
        }
    }

    /**
     * Adds every quad of {@code model}, the part model {@code id}; {@code tint} maps the part's own tint indices to the rod's
     * (-1: not tinted). Another mod's wrapper of that model may throw while it gives its quads: that comes out as a
     * {@link PartFailure} naming the model.
     */
    QuadSet add(ResourceLocation id, @Nullable BakedModel model, IntUnaryOperator tint) {
        try {
            return add(model, tint);
        } catch (RuntimeException e) {
            throw new PartFailure(id, model, e);
        }
    }

    /** The same for a model drawn by code, whose quads are read only while the world is drawn. */
    QuadSet add(@Nullable BakedModel model, IntUnaryOperator tint) {
        if (model == null) {
            return this;
        }
        RandomSource random = RandomSource.create(42L);
        for (BakedQuad quad : model.getQuads(null, null, random)) {
            general.add(retint(quad, tint));
        }
        for (Direction side : SIDES) {
            for (BakedQuad quad : model.getQuads(null, side, random)) {
                sided[side.ordinal()].add(retint(quad, tint));
            }
        }
        return this;
    }

    List<BakedQuad> get(@Nullable Direction side) {
        return side == null ? general : sided[side.ordinal()];
    }

    /** Every quad, whatever its side. */
    List<BakedQuad> all() {
        List<BakedQuad> all = new ArrayList<>(general);
        for (List<BakedQuad> quads : sided) {
            all.addAll(quads);
        }
        return all;
    }

    private static BakedQuad retint(BakedQuad quad, IntUnaryOperator tint) {
        int index = quad.isTinted() ? tint.applyAsInt(quad.getTintIndex()) : -1;
        if (index == quad.getTintIndex()) {
            return quad;
        }
        return new BakedQuad(quad.getVertices(), index, quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    /** A part model that could not give its quads; its message names the model's id and class (the mod that wrapped it). */
    static final class PartFailure extends RuntimeException {
        final ResourceLocation id;

        PartFailure(ResourceLocation id, BakedModel model, RuntimeException cause) {
            super("Rod part model " + id + " (" + model.getClass().getName() + ") could not give its quads: " + cause, cause);
            this.id = id;
        }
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
