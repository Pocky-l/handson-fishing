package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Quads drawn through a mirroring pose (a rod in the left tracked hand, VR): their corners come out wound the wrong way round,
 * and a render type that culls would show the rod's far sides through its near ones. Each quad's corners are passed on in the
 * opposite order. A corner starts at {@code addVertex} and is done with its normal, which everything drawn here gives last.
 */
final class MirroredQuads implements VertexConsumer {
    private static final int CORNERS = 4;

    private final VertexConsumer out;
    private final float[] places = new float[CORNERS * 3];
    /** Colour, overlay and light, each corner's two halves in turn. */
    private final int[] data = new int[CORNERS * 8];
    private final float[] shape = new float[CORNERS * 5];
    private int corner;

    private MirroredQuads(VertexConsumer out) {
        this.out = out;
    }

    /** {@code buffers} for quads drawn through a mirroring pose. */
    static RodBuffers of(RodBuffers buffers) {
        return type -> new MirroredQuads(buffers.getBuffer(type));
    }

    @Override
    public VertexConsumer setColor(int argb) {
        return setColor(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24);
    }

    /** The glint's place, which nothing drawn here has. */
    @Override
    public VertexConsumer setUv3(float u, float v) {
        return this;
    }

    /** Quads have none. */
    @Override
    public VertexConsumer setLineWidth(float width) {
        return this;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        places[corner * 3] = x;
        places[corner * 3 + 1] = y;
        places[corner * 3 + 2] = z;
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        data[corner * 8] = red;
        data[corner * 8 + 1] = green;
        data[corner * 8 + 2] = blue;
        data[corner * 8 + 3] = alpha;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        shape[corner * 5] = u;
        shape[corner * 5 + 1] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        data[corner * 8 + 4] = u;
        data[corner * 8 + 5] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        data[corner * 8 + 6] = u;
        data[corner * 8 + 7] = v;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        shape[corner * 5 + 2] = x;
        shape[corner * 5 + 3] = y;
        shape[corner * 5 + 4] = z;
        if (++corner == CORNERS) {
            corner = 0;
            pass();
        }
        return this;
    }

    private void pass() {
        for (int i = CORNERS - 1; i >= 0; i--) {
            int d = i * 8;
            int s = i * 5;
            out.addVertex(places[i * 3], places[i * 3 + 1], places[i * 3 + 2]).setColor(data[d], data[d + 1], data[d + 2], data[d + 3])
                    .setUv(shape[s], shape[s + 1]).setUv1(data[d + 4], data[d + 5]).setUv2(data[d + 6], data[d + 7])
                    .setNormal(shape[s + 2], shape[s + 3], shape[s + 4]);
        }
    }
}
