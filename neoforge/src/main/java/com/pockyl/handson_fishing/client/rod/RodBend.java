package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The rod bowing under a catch, as a fast spinning rod does: the handle stays straight, the middle section bends a little, the
 * thin tip most, all toward the line. Every point of the rod above the handle is carried along one arc in the rod's model
 * pixels, so the sections, the guides and the line through them stay joined; long faces are cut into one-pixel slices so the
 * bend reads as a curve, each slice lit by its own turn.
 */
public final class RodBend {
    /** Below this the rod is drawn straight, from its baked model. */
    static final float MIN = 0.01F;
    /** Where the handle ends and the bend starts, and how long the rod is from there to the tip, in pixels. */
    private static final float BASE_Y = 10.0F;
    private static final float LENGTH = RodLayout.TIP[1] - BASE_Y;
    /** The tip's turn at full load, and how the turn grows along the rod (above 1: the tip bends most). */
    private static final float FULL_TURN = 75.0F * Mth.DEG_TO_RAD;
    private static final float ACTION = 1.8F;
    private static final int STEPS = 30;
    /** The rod's axis above the handle, in model pixels (x, z). */
    private static final float AXIS = 8.0F;
    /** Toward the line when there is none to look at: the guides' side. */
    private static final Vector3f GUIDES_SIDE = new Vector3f(0.0F, 0.0F, -1.0F);
    /** The last way each holder's line ran, for a shader's shadow pass (drawn from the sun) and a screen's doll: no camera's view there. */
    private static final Map<Integer, Vector3f> LAST_WAY = new HashMap<>();

    /** Along the rod from the handle, at each step: the turn, and the axis' rise and its lean toward the line. */
    private final float[] turn = new float[STEPS + 1];
    private final float[] rise = new float[STEPS + 1];
    private final float[] lean = new float[STEPS + 1];
    // Scratch for drawing: the rod is drawn every frame, hundreds of vertices, so nothing is allocated per quad or vertex.
    private final Corner[] corners = {new Corner(), new Corner(), new Corner(), new Corner()};
    private final Corner p0 = new Corner();
    private final Corner p1 = new Corner();
    private final Corner q0 = new Corner();
    private final Corner q1 = new Corner();
    private final Vector3f face = new Vector3f();
    private final Vector3f at = new Vector3f();
    private final Vector3f normal = new Vector3f();
    /** The way the rod bends, a unit vector across it (y 0). */
    private final Vector3f way;

    private RodBend(float amount, Vector3f way) {
        this.way = way;
        float step = LENGTH / STEPS;
        for (int i = 0; i <= STEPS; i++) {
            turn[i] = FULL_TURN * amount * (float) Math.pow((float) i / STEPS, ACTION);
            if (i > 0) {
                float mid = (turn[i] + turn[i - 1]) * 0.5F;
                rise[i] = rise[i - 1] + Mth.cos(mid) * step;
                lean[i] = lean[i - 1] + Mth.sin(mid) * step;
            }
        }
    }

    /**
     * How {@code holder}'s rod bends now, or null when it is straight. {@code toModel} turns view space into the rod's model
     * pixels (the pose's inverse).
     */
    @Nullable
    static RodBend of(@Nullable LivingEntity holder, Matrix4f toModel, float partialTick) {
        float amount = CastMotion.bend(holder, partialTick);
        if (holder == null || amount < MIN) {
            return null;
        }
        return new RodBend(amount, way(holder, toModel, partialTick));
    }

    /**
     * A rod bent toward {@code x}, {@code z} across it (model axes), as far as that vector is long: 1 at full load; null when it is
     * too short to show. For a rod in a tracked hand (VR), whose load is known in the world.
     */
    @Nullable
    public static RodBend toward(float x, float z) {
        float amount = Mth.sqrt(x * x + z * z);
        return amount < MIN ? null : new RodBend(amount, new Vector3f(x / amount, 0.0F, z / amount));
    }

    /** Toward the float, across the rod: the line pulls the tip that way. */
    private static Vector3f way(LivingEntity holder, Matrix4f toModel, float partialTick) {
        Vector3f last = LAST_WAY.get(holder.getId());
        TackleEntity tackle = holder instanceof Player player ? AnglerLink.of(player) : null;
        if (Hanging.shadowPass() || RodTips.flat() || tackle == null) {
            return last != null ? new Vector3f(last) : new Vector3f(GUIDES_SIDE);
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 at = tackle.getPosition(partialTick).subtract(camera.position());
        Vector3f inView = Hanging.worldToView(camera).transform(new Vector3f((float) at.x, (float) at.y, (float) at.z));
        Vector3f way = toModel.transformPosition(inView).sub(RodLayout.TIP[0], RodLayout.TIP[1], RodLayout.TIP[2]);
        way.y = 0.0F;
        if (way.lengthSquared() < 1.0E-4F) {
            way.set(GUIDES_SIDE);
        }
        way.normalize();
        LAST_WAY.put(holder.getId(), new Vector3f(way));
        if (LAST_WAY.size() > 64) {
            LAST_WAY.clear();
        }
        return way;
    }

    /** Moves {@code point} (model pixels) where the bent rod carries it. */
    public Vector3f apply(Vector3f point) {
        float s = point.y - BASE_Y;
        if (s <= 0.0F) {
            return point;
        }
        float at = Math.min(s / LENGTH * STEPS, STEPS);
        int i = Math.min((int) at, STEPS - 1);
        float t = at - i;
        float angle = Mth.lerp(t, turn[i], turn[i + 1]);
        // Past the tip (nothing is) the last step goes on straight.
        float over = Math.max(0.0F, s - LENGTH);
        float up = Mth.lerp(t, rise[i], rise[i + 1]) + over * Mth.cos(angle);
        float out = Mth.lerp(t, lean[i], lean[i + 1]) + over * Mth.sin(angle);
        float ox = point.x - AXIS;
        float oz = point.z - AXIS;
        float along = ox * way.x + oz * way.z;
        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);
        point.set(AXIS + out * way.x + ox - along * way.x + along * cos * way.x,
                BASE_Y + up - along * sin,
                AXIS + out * way.z + oz - along * way.z + along * cos * way.z);
        return point;
    }

    /** Turns {@code normal} as the rod is turned at height {@code y} (model pixels). */
    private Vector3f turn(Vector3f normal, float y) {
        float s = y - BASE_Y;
        if (s <= 0.0F) {
            return normal;
        }
        float at = Math.min(s / LENGTH * STEPS, STEPS);
        int i = Math.min((int) at, STEPS - 1);
        float angle = Mth.lerp(at - i, turn[i], turn[i + 1]);
        float cos = Mth.cos(angle);
        float sin = Mth.sin(angle);
        float along = normal.x * way.x + normal.z * way.z;
        float up = normal.y;
        float wx = normal.x - along * way.x;
        float wz = normal.z - along * way.z;
        // The rod's up leans toward the line; the way toward the line tips down.
        float newAlong = along * cos + up * sin;
        float newUp = up * cos - along * sin;
        return normal.set(wx + newAlong * way.x, newUp, wz + newAlong * way.z);
    }

    /**
     * Draws {@code quads} (a composed rod's, in block units) bent, with the pose in model pixels; tinted quads take the item's
     * colours as the item renderer gives them.
     */
    void draw(PoseStack pose, MultiBufferSource buffers, List<BakedQuad> quads, ItemStack stack, int light, int overlay) {
        Matrix4f matrix = pose.last().pose();
        Matrix3f normals = pose.last().normal();
        Corner[] c = corners;
        RodParts parts = RodParts.of(stack);
        for (BakedQuad quad : quads) {
            VertexConsumer out = ItemRenderer.getFoilBuffer(buffers, PartSheets.cutout(quad), true, stack.hasFoil());
            int colour = quad.isTinted() && parts != null ? parts.tint(quad.tintIndex()) : -1;
            float r = (colour >> 16 & 255) / 255.0F;
            float g = (colour >> 8 & 255) / 255.0F;
            float b = (colour & 255) / 255.0F;
            float top = -Float.MAX_VALUE;
            for (int v = 0; v < 4; v++) {
                c[v].read(quad, v);
                top = Math.max(top, c[v].y);
            }
            face.set(quad.direction().getUnitVec3f());
            if (top <= BASE_Y || face.y != 0.0F) {
                emit(out, matrix, normals, c[0], c[1], c[2], c[3], face, r, g, b, light, overlay);
                continue;
            }
            // A side face: cut into one-pixel slices along its height so it follows the curve.
            boolean firstEdgeUp = Math.abs(c[1].y - c[0].y) > Math.abs(c[2].y - c[1].y);
            Corner a0 = c[0];
            Corner a1 = firstEdgeUp ? c[1] : c[3];
            Corner b0 = firstEdgeUp ? c[3] : c[1];
            Corner b1 = c[2];
            int slices = Math.max(1, Mth.ceil(Math.abs(a1.y - a0.y)));
            for (int k = 0; k < slices; k++) {
                float t0 = (float) k / slices;
                float t1 = (float) (k + 1) / slices;
                p0.lerp(a0, a1, t0);
                p1.lerp(a0, a1, t1);
                q0.lerp(b0, b1, t0);
                q1.lerp(b0, b1, t1);
                if (firstEdgeUp) {
                    emit(out, matrix, normals, p0, p1, q1, q0, face, r, g, b, light, overlay);
                } else {
                    emit(out, matrix, normals, p0, q0, q1, p1, face, r, g, b, light, overlay);
                }
            }
        }
    }

    private void emit(VertexConsumer out, Matrix4f matrix, Matrix3f normals, Corner v0, Corner v1, Corner v2, Corner v3, Vector3f face,
            float r, float g, float b, int light, int overlay) {
        vertex(out, matrix, normals, v0, face, r, g, b, light, overlay);
        vertex(out, matrix, normals, v1, face, r, g, b, light, overlay);
        vertex(out, matrix, normals, v2, face, r, g, b, light, overlay);
        vertex(out, matrix, normals, v3, face, r, g, b, light, overlay);
    }

    private void vertex(VertexConsumer out, Matrix4f matrix, Matrix3f normals, Corner v, Vector3f face, float r, float g, float b,
        int light, int overlay) {
        apply(at.set(v.x, v.y, v.z));
        normals.transform(turn(normal.set(face), v.y));
        out.addVertex(matrix, at.x, at.y, at.z).setColor(r, g, b, 1.0F).setUv(v.u, v.v).setOverlay(overlay)
                .setLight(Math.max(light & 0xFFFF, v.light & 0xFFFF) | Math.max(light >>> 16, v.light >>> 16) << 16)
                .setNormal(normal.x, normal.y, normal.z);
    }

    /** One corner of a baked quad: its place in model pixels, texture coordinates and baked light. */
    private static final class Corner {
        float x;
        float y;
        float z;
        float u;
        float v;
        int light;

        /** Reads corner {@code index} of a quad: its place in pixels, its texture point, its own light. */
        void read(BakedQuad quad, int index) {
            x = quad.position(index).x() * 16.0F;
            y = quad.position(index).y() * 16.0F;
            z = quad.position(index).z() * 16.0F;
            u = net.minecraft.client.model.geom.builders.UVPair.unpackU(quad.packedUV(index));
            v = net.minecraft.client.model.geom.builders.UVPair.unpackV(quad.packedUV(index));
            int emission = quad.lightEmission();
            light = emission << 4 | emission << 20;
        }

        void lerp(Corner from, Corner to, float t) {
            x = Mth.lerp(t, from.x, to.x);
            y = Mth.lerp(t, from.y, to.y);
            z = Mth.lerp(t, from.z, to.z);
            u = Mth.lerp(t, from.u, to.u);
            v = Mth.lerp(t, from.v, to.v);
            light = from.light;
        }
    }
}
