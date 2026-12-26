package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.SceneBuffers;
import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The journal of the hand, taken apart: its covers, spine, leaves, ribbon, float and cord, each turned by how far the book is open. Shut
 * and tied they are the item's own model pixel for pixel, so the book that opens is the one that was held. Drawn in the pixels of the
 * library's book, which writes the pages on it.
 */
public final class JournalBody {
    /** Its models under {@code models/diegesis/journal}, each baked on its own. */
    private static final Map<String, StandaloneModelKey<List<BakedQuad>>> PARTS = Stream.of("spine", "cord_spine", "cover_front",
            "cover_back", "cord_back", "pages_front_0", "pages_front_1", "pages_front_2", "pages_back_0", "pages_back_1", "pages_back_2",
            "ribbon", "float").collect(Collectors.toUnmodifiableMap(Function.identity(),
                    name -> new StandaloneModelKey<>(() -> HandsOnFishing.MOD_ID + ":diegesis/journal/" + name)));

    /** A pixel of the item in the library's book pixels: its page is then exactly the item's page. */
    private static final float K = 0.48F;
    /** The item's axes in the book's: its height runs up the page, its front faces the reader. */
    private static final Quaternionfc LAID = new Quaternionf().setFromNormalized(
            new Matrix3f(0.0F, -1.0F, 0.0F, 0.0F, 0.0F, 1.0F, -1.0F, 0.0F, 0.0F));
    /** The library's pages stand so far from the fold, and it shifts the shut book by so much to hang it by its middle. */
    private static final float PAGE_GAP = 0.0648F;
    private static final float SHUT_SHIFT = 2.16F;
    /** How far a cover turns, as the library turns its pages. */
    private static final float COVER_TURN = 1.4625F;
    private static final float FOLD = 12.5F;
    /** The spine shrinks by this much under the open covers, or their end faces would flicker through it. */
    private static final float SPINE_CLEAR = 0.008F;
    private static final int LEAVES = 3;
    /** Open, the leaves lie this much under the written page, or the top one would flicker through its edge. */
    private static final float SUNK = 0.12F;

    /** The cord: half its width, where it goes round the book, and how thick it is once it hangs. */
    private static final float CORD_HALF = 0.55F;
    private static final float CORD_Y = 5.5F;
    private static final float CORD_THICK = 0.5F;
    /** Its links, degrees down from where they lay, from the fast end to the free one: it leaves the book sideways and hangs. */
    private static final float[] FRONT_HANG = {12.0F, 34.0F, 58.0F, 78.0F, 88.0F};
    private static final float[] SIDE_HANG = {35.0F, 68.0F, 86.0F};
    private static final float FRONT_LINK = 11.1F / FRONT_HANG.length;
    private static final float SIDE_LINK = 5.1F / SIDE_HANG.length;
    /** How far along the front cord its float is tied. */
    private static final float FLOAT_AT = 9.05F;

    private JournalBody() {
    }

    public static void registerModels(ModelEvent.RegisterStandalone event) {
        PARTS.forEach((name, key) -> event.register(key, new SimpleUnbakedStandaloneModel<>(HandsOnFishing.id("diegesis/journal/" + name),
                (model, baker, debugName) -> List.copyOf(model.bakeTopGeometry(model.getTopTextureSlots(), baker, BlockModelRotation.IDENTITY).getAll()))));
    }

    private static List<BakedQuad> quads(String part) {
        List<BakedQuad> quads = Minecraft.getInstance().getModelManager().getStandaloneModel(PARTS.get(part));
        return quads == null ? List.of() : quads;
    }

    /**
     * {@code pose} in the pixels of the library's book; {@code openness} 0 shut to 1 open; {@code ribbon}: how far the ribbon is pulled
     * down, in the item's pixels.
     */
    static void paint(PoseStack pose, SceneBuffers buffers, int light, float openness, Cord cord, float ribbon) {
        List<BakedQuad> spine = quads("spine");
        if (spine.isEmpty()) {
            return;
        }
        // All of it is on one texture, whichever atlas that lies on.
        // Culled: the ribbon's two sides lie in one plane, and entityCutout draws both sides since 26.1.
        VertexConsumer out = buffers.getBuffer(RenderTypes.entityCutoutCull(spine.get(0).materialInfo().sprite().atlasLocation()));
        float shut = 1.0F - openness;
        float turn = COVER_TURN * openness;
        float rise = -1.5F * Mth.sin(turn);
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotation(Mth.HALF_PI * shut));
        pose.translate(8.0F * K, PAGE_GAP + 12.5F * K - SHUT_SHIFT * shut, -8.0F * K);
        pose.mulPose(new Quaternionf(LAID));
        pose.scale(K, K, K);

        pose.pushPose();
        float small = 1.0F - SPINE_CLEAR * openness;
        pose.translate(0.1F * openness, 8.0F * (1.0F - small), 0.0F);
        pose.scale(1.0F, small, 1.0F);
        part(pose, out, "spine", light);
        part(pose, out, "cord_spine", light);
        pose.popPose();

        pose.pushPose();
        turn(pose, -turn, 6.5F);
        part(pose, out, "cover_front", light);
        frontCord(pose, out, light, cord);
        pose.popPose();

        pose.pushPose();
        turn(pose, turn, 9.5F);
        part(pose, out, "cover_back", light);
        part(pose, out, "cord_back", light);
        sideCord(pose, out, light, cord);
        pose.popPose();

        float sunk = SUNK * openness;
        for (int leaf = 0; leaf < LEAVES; leaf++) {
            // Open, the leaves lie fanned out a little, one edge beside the other.
            float fan = -0.5F * leaf * openness;
            for (boolean front : new boolean[] {true, false}) {
                pose.pushPose();
                pose.translate(rise, 0.0F, 0.0F);
                turn(pose, front ? -turn : turn, 8.0F);
                pose.translate(fan, 0.0F, front ? -sunk : sunk);
                part(pose, out, (front ? "pages_front_" : "pages_back_") + leaf, light);
                pose.popPose();
            }
        }

        pose.pushPose();
        pose.translate(rise, 0.0F, 0.0F);
        turn(pose, turn, 8.0F);
        pose.translate(0.0F, -ribbon, 0.25F * openness);
        part(pose, out, "ribbon", light);
        pose.popPose();
        pose.popPose();
    }

    /** Turns about the fold at depth {@code z}. */
    private static void turn(PoseStack pose, float angle, float z) {
        pose.translate(FOLD, 0.0F, z);
        pose.mulPose(Axis.YP.rotation(angle));
        pose.translate(-FOLD, 0.0F, -z);
    }

    private static void part(PoseStack pose, VertexConsumer out, String name, int light) {
        pose.pushPose();
        pose.scale(16.0F, 16.0F, 16.0F);
        QuadInstance instance = new QuadInstance();
        instance.setLightCoords(light);
        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
        for (BakedQuad quad : quads(name)) {
            out.putBakedQuad(pose.last(), quad, instance);
        }
        pose.popPose();
    }

    // ---- The cord ----

    /** The length over the front cover, fast at the spine; its free end carries the float. */
    private static void frontCord(PoseStack pose, VertexConsumer out, int light, Cord cord) {
        float loose = cord.loose();
        float hang = eased(loose);
        // Coming undone it jumps off the leather, or it would be drawn through the float.
        float lift = -0.1F * loose - 1.2F * Mth.sin(Mth.PI * loose);
        Vector3f along = new Vector3f(-1.0F, 0.0F, 0.0F);
        Vector3f[] points = links(new Vector3f(13.55F, CORD_Y, 5.45F), along, FRONT_LINK, FRONT_HANG, hang, cord.swing());
        for (int i = 1; i < points.length; i++) {
            points[i].z += lift;
        }
        strip(pose, out, points, new Vector3f(0.0F, 0.0F, -1.0F), 1.0F, CORD_THICK * hang, light,
                3.0F, 5.75F, 5.0F, 5.75F, 3.0F, 5.5F);

        int link = Math.min((int) (FLOAT_AT / FRONT_LINK), points.length - 2);
        Vector3f tied = new Vector3f(points[link]).lerp(points[link + 1], FLOAT_AT / FRONT_LINK - link);
        pose.pushPose();
        pose.translate(tied.x, tied.y, lift);
        pose.mulPose(Axis.ZP.rotation(0.1F * hang + 0.6F * cord.swing()));
        pose.translate(-4.5F, -CORD_Y, 0.0F);
        part(pose, out, "float", light);
        pose.popPose();
    }

    /** The short length over the edges of the pages, fast at the back cover: loose, it hangs off the cover's edge. */
    private static void sideCord(PoseStack pose, VertexConsumer out, int light, Cord cord) {
        float hang = eased(cord.loose());
        float aside = Mth.HALF_PI * hang;
        Vector3f along = new Vector3f(-Mth.sin(aside), 0.0F, -Mth.cos(aside));
        Vector3f outward = new Vector3f(-Mth.cos(aside), 0.0F, Mth.sin(aside));
        Vector3f[] points = links(new Vector3f(2.45F, CORD_Y, 10.55F), along, SIDE_LINK, SIDE_HANG, hang, -0.7F * cord.swing());
        strip(pose, out, points, outward, -1.0F, CORD_THICK * hang, light, 6.0F, 4.75F, 6.0F, 3.0F, 4.25F, 6.0F);
    }

    /** The ends of the links of a cord from {@code from}, straight along {@code along} while tied. */
    private static Vector3f[] links(Vector3f from, Vector3f along, float length, float[] hangs, float hang, float swing) {
        Vector3f[] points = new Vector3f[hangs.length + 1];
        points[0] = from;
        for (int i = 0; i < hangs.length; i++) {
            float down = (float) Math.toRadians(hangs[i]) * hang - swing * (i + 1) / hangs.length;
            points[i + 1] = new Vector3f(along).mul(length * Mth.cos(down)).add(0.0F, -length * Mth.sin(down), 0.0F).add(points[i]);
        }
        return points;
    }

    /**
     * A strip along {@code points}, its links meeting on one line at every bend. {@code outward} is the way its face looks,
     * {@code upSign} which side of it is up; the sheet's pixels (0 to 16 over the sheet) run from {@code u0} to {@code u1} along the
     * face from {@code v} down, and from {@code backU0} to {@code backU1} along the back from {@code backV}.
     */
    private static void strip(PoseStack pose, VertexConsumer out, Vector3f[] points, Vector3f outward, float upSign, float thick, int light,
            float u0, float u1, float v, float backU0, float backU1, float backV) {
        TextureAtlasSprite sprite = quads("spine").get(0).materialInfo().sprite();
        int links = points.length - 1;
        Vector3f[] ups = new Vector3f[points.length];
        for (int i = 0; i <= links; i++) {
            Vector3f before = way(points, Math.max(0, i - 1));
            Vector3f across = new Vector3f(before).add(way(points, Math.min(links - 1, i))).normalize();
            // Longer at a bend, so that the links keep their width.
            float mitre = CORD_HALF / Math.max(0.7F, across.dot(before));
            ups[i] = new Vector3f(outward).cross(across).normalize().mul(upSign * mitre);
        }
        Vector3f raised = new Vector3f(outward).mul(thick);
        float texel = 0.25F;
        for (int i = 0; i < links; i++) {
            Vector3f topA = new Vector3f(points[i]).add(ups[i]);
            Vector3f topB = new Vector3f(points[i + 1]).add(ups[i + 1]);
            Vector3f lowA = new Vector3f(points[i]).sub(ups[i]);
            Vector3f lowB = new Vector3f(points[i + 1]).sub(ups[i + 1]);
            float a = Mth.lerp((float) i / links, u0, u1);
            float b = Mth.lerp((float) (i + 1) / links, u0, u1);
            float backA = Mth.lerp((float) i / links, backU0, backU1);
            float backB = Mth.lerp((float) (i + 1) / links, backU0, backU1);
            Vector3f topAOut = new Vector3f(topA).add(raised);
            Vector3f topBOut = new Vector3f(topB).add(raised);
            Vector3f lowAOut = new Vector3f(lowA).add(raised);
            Vector3f lowBOut = new Vector3f(lowB).add(raised);
            quad(pose, out, sprite, light, outward, topAOut, lowAOut, lowBOut, topBOut, a, b, v, v + texel);
            quad(pose, out, sprite, light, new Vector3f(outward).negate(), topA, lowA, lowB, topB, backA, backB, backV, backV + texel);
            if (thick > 0.01F) {
                Vector3f up = new Vector3f(ups[i]).normalize();
                quad(pose, out, sprite, light, up, topA, topAOut, topBOut, topB, a, b, v, v + texel);
                quad(pose, out, sprite, light, up.negate(new Vector3f()), lowA, lowAOut, lowBOut, lowB, a, b, v, v + texel);
                if (i == links - 1) {
                    quad(pose, out, sprite, light, way(points, i), topB, topBOut, lowBOut, lowB, b - Math.signum(u1 - u0) * texel, b, v, v + texel);
                }
            }
        }
    }

    private static Vector3f way(Vector3f[] points, int link) {
        return new Vector3f(points[link + 1]).sub(points[link]).normalize();
    }

    /** The corners in order round the face; they are taken the other way round where the face would look away from {@code normal}. */
    private static void quad(PoseStack pose, VertexConsumer out, TextureAtlasSprite sprite, int light, Vector3f normal, Vector3f a, Vector3f b,
            Vector3f c, Vector3f d, float u0, float u1, float v0, float v1) {
        Vector3f looks = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
        // A sprite is asked in parts of itself, not in sixteenths.
        float left = sprite.getU(u0 / 16.0F);
        float right = sprite.getU(u1 / 16.0F);
        float top = sprite.getV(v0 / 16.0F);
        float low = sprite.getV(v1 / 16.0F);
        if (looks.dot(normal) >= 0.0F) {
            vertex(pose, out, light, normal, a, left, top);
            vertex(pose, out, light, normal, b, left, low);
            vertex(pose, out, light, normal, c, right, low);
            vertex(pose, out, light, normal, d, right, top);
        } else {
            vertex(pose, out, light, normal, d, right, top);
            vertex(pose, out, light, normal, c, right, low);
            vertex(pose, out, light, normal, b, left, low);
            vertex(pose, out, light, normal, a, left, top);
        }
    }

    private static void vertex(PoseStack pose, VertexConsumer out, int light, Vector3f normal, Vector3f at, float u, float v) {
        out.addVertex(pose.last().pose(), at.x, at.y, at.z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose.last(), normal.x, normal.y, normal.z);
    }

    private static float eased(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    /** {@code light} raised to {@code least}, block and sky each. */
    static int atLeast(int light, int least) {
        return LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(light), least), Math.max(LightCoordsUtil.sky(light), least));
    }
}
