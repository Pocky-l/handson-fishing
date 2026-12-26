package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * The library's book drawn without the page arrows of its own: they are rows of big pixels, and the journal's are in pencil
 * ({@link AnglerJournal}). They are known by the two colours they come in, which nothing else on these pages is filled with; the clicks on
 * them stay the library's. Only the type its fills are drawn with is looked at, never the letters'.
 */
final class PlainPages {
    private static final int INK = 0x4A3418;
    private static final int LIT = 0x8A5A2B;
    private static final RenderType FILLS = RenderType.text(InventoryMenu.BLOCK_ATLAS);

    private PlainPages() {
    }

    static MultiBufferSource of(MultiBufferSource buffers) {
        return type -> type == FILLS ? new WithoutArrows(buffers.getBuffer(type)) : buffers.getBuffer(type);
    }

    private static final class WithoutArrows implements VertexConsumer {
        private final VertexConsumer to;
        private boolean left;
        private float x;
        private float y;
        private float z;

        private WithoutArrows(VertexConsumer to) {
            this.to = to;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            // The colour comes next and tells whether it is drawn.
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            int colour = red << 16 | green << 8 | blue;
            left = colour == INK || colour == LIT;
            if (!left) {
                to.addVertex(x, y, z).setColor(red, green, blue, alpha);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (!left) {
                to.setUv(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (!left) {
                to.setUv1(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (!left) {
                to.setUv2(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (!left) {
                to.setNormal(x, y, z);
            }
            return this;
        }
    }
}
