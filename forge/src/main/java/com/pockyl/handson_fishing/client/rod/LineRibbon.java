package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.look.LineStyle;
import com.pockyl.handson_fishing.look.Ramp;

/**
 * The fishing line as it is drawn everywhere: a flat ribbon turned to the eye, so it reads as one even line from any side and
 * can run anywhere at any length. Coordinates are in whatever units the pose works in; {@code width} is in the same. A line of
 * a {@link LineStyle} takes its tones from its ramp (a braided one changes tone every unit along it, the pose's pixel) and a
 * glowing one ignores the world's light.
 */
final class LineRibbon {
    private final VertexConsumer out;
    private final Matrix4f pose;
    private final Vector3f eye;
    private final int light;
    @Nullable
    private final Ramp ramp;
    private final LineStyle style;
    private final int rgb;
    private final float half;
    private final boolean shadow = Hanging.shadowPass();

    LineRibbon(VertexConsumer out, Matrix4f pose, Vector3f eye, int light, int rgb, float width) {
        this(out, pose, eye, light, null, LineStyle.PLAIN, rgb, width);
    }

    /** A line of {@code style} in the tones of {@code ramp}. */
    LineRibbon(VertexConsumer out, Matrix4f pose, Vector3f eye, int light, Ramp ramp, LineStyle style, float width) {
        this(out, pose, eye, light, ramp, style, style.tone(ramp, 0), width);
    }

    private LineRibbon(VertexConsumer out, Matrix4f pose, Vector3f eye, int light, @Nullable Ramp ramp, LineStyle style, int rgb,
            float width) {
        this.out = out;
        this.pose = pose;
        this.eye = eye;
        this.light = style.fullBright() ? LightTexture.FULL_BRIGHT : light;
        this.ramp = ramp;
        this.style = style;
        this.rgb = rgb;
        this.half = width / 2.0F;
    }

    /** The line through every point in turn, its full width all along. */
    void path(Vector3f... points) {
        path(points, null);
    }

    void segment(Vector3f from, Vector3f to) {
        path(from, to);
    }

    /**
     * The line through every point in turn as one unbroken band: each point's edge is turned by the line on both sides of it,
     * so bends show no notches. {@code widths} scales the width at each point (1: full); null keeps it full.
     */
    void path(Vector3f[] points, float[] widths) {
        if (shadow) {
            // A line a fraction of a pixel wide is thinner than a texel of a shader's shadow map: its shadow came out broken and
            // crooked. A real line casts none worth seeing, so it casts none.
            return;
        }
        Vector3f[] sides = new Vector3f[points.length];
        for (int i = 0; i < points.length; i++) {
            Vector3f along = new Vector3f(points[Math.min(i + 1, points.length - 1)]).sub(points[Math.max(i - 1, 0)]);
            Vector3f toEye = new Vector3f(eye).sub(points[i]);
            Vector3f side = along.cross(toEye, new Vector3f());
            sides[i] = side.lengthSquared() < 1.0e-12F ? null : side.normalize(half * (widths == null ? 1.0F : widths[i]));
        }
        boolean alternates = ramp != null && style.alternates();
        float travelled = 0.0F;
        for (int i = 1; i < points.length; i++) {
            Vector3f from = points[i - 1];
            Vector3f to = points[i];
            Vector3f start = sides[i - 1];
            Vector3f end = sides[i];
            float length = new Vector3f(to).sub(from).length();
            if (start == null || end == null || length < 1.0e-4F) {
                continue;
            }
            if (!alternates) {
                quad(from, start, to, end, rgb);
                continue;
            }
            // A piece per unit of the whole path, each in its own tone: the braid runs on across the bends.
            float at = 0.0F;
            while (at < 1.0F) {
                int index = (int) Math.floor(travelled + at * length);
                float next = Math.min(1.0F, Math.max(at + 1.0e-3F, (index + 1 - travelled) / length));
                quad(lerp(from, to, at), lerp(start, end, at), lerp(from, to, next), lerp(start, end, next), style.tone(ramp, index));
                at = next;
            }
            travelled += length;
        }
    }

    private void quad(Vector3f from, Vector3f start, Vector3f to, Vector3f end, int color) {
        vertex(from.x - start.x, from.y - start.y, from.z - start.z, color);
        vertex(from.x + start.x, from.y + start.y, from.z + start.z, color);
        vertex(to.x + end.x, to.y + end.y, to.z + end.z, color);
        vertex(to.x - end.x, to.y - end.y, to.z - end.z, color);
    }

    private static Vector3f lerp(Vector3f from, Vector3f to, float t) {
        return new Vector3f(from).lerp(to, t);
    }

    private void vertex(float x, float y, float z, int color) {
        out.vertex(pose, x, y, z).color(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, 255).uv2(light).endVertex();
    }
}
