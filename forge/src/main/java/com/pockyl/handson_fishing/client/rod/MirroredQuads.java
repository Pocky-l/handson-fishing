package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Quads drawn through a mirroring pose (a rod in the left tracked hand, VR): their corners come out wound the wrong way round,
 * and a render type that culls would show the rod's far sides through its near ones. Each quad's corners are passed on in the
 * opposite order.
 */
final class MirroredQuads implements VertexConsumer {
    private static final int CORNERS = 4;

    private final VertexConsumer out;
    private final double[] places = new double[CORNERS * 3];
    /** Colour, overlay and light, each corner's two halves in turn. */
    private final int[] data = new int[CORNERS * 8];
    private final float[] shape = new float[CORNERS * 5];
    private int corner;

    MirroredQuads(VertexConsumer out) {
        this.out = out;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        places[corner * 3] = x;
        places[corner * 3 + 1] = y;
        places[corner * 3 + 2] = z;
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        data[corner * 8] = red;
        data[corner * 8 + 1] = green;
        data[corner * 8 + 2] = blue;
        data[corner * 8 + 3] = alpha;
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        shape[corner * 5] = u;
        shape[corner * 5 + 1] = v;
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {
        data[corner * 8 + 4] = u;
        data[corner * 8 + 5] = v;
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {
        data[corner * 8 + 6] = u;
        data[corner * 8 + 7] = v;
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        shape[corner * 5 + 2] = x;
        shape[corner * 5 + 3] = y;
        shape[corner * 5 + 4] = z;
        return this;
    }

    @Override
    public void endVertex() {
        if (++corner < CORNERS) {
            return;
        }
        corner = 0;
        for (int i = CORNERS - 1; i >= 0; i--) {
            int d = i * 8;
            int s = i * 5;
            out.vertex(places[i * 3], places[i * 3 + 1], places[i * 3 + 2]).color(data[d], data[d + 1], data[d + 2], data[d + 3])
                    .uv(shape[s], shape[s + 1]).overlayCoords(data[d + 4], data[d + 5]).uv2(data[d + 6], data[d + 7])
                    .normal(shape[s + 2], shape[s + 3], shape[s + 4]).endVertex();
        }
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha) {
        out.defaultColor(red, green, blue, alpha);
    }

    @Override
    public void unsetDefaultColor() {
        out.unsetDefaultColor();
    }
}
