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
        private double x;
        private double y;
        private double z;
        private boolean left;

        private WithoutArrows(VertexConsumer to) {
            this.to = to;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            // The colour comes next and tells whether it is drawn.
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            int colour = red << 16 | green << 8 | blue;
            left = colour == INK || colour == LIT;
            if (!left) {
                to.vertex(x, y, z).color(red, green, blue, alpha);
            }
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            if (!left) {
                to.uv(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            if (!left) {
                to.overlayCoords(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            if (!left) {
                to.uv2(u, v);
            }
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            if (!left) {
                to.normal(x, y, z);
            }
            return this;
        }

        @Override
        public void endVertex() {
            if (!left) {
                to.endVertex();
            }
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
            to.defaultColor(red, green, blue, alpha);
        }

        @Override
        public void unsetDefaultColor() {
            to.unsetDefaultColor();
        }
    }
}
