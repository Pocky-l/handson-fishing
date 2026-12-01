package com.pockyl.handson_fishing.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.tackle.WaterSurface;

/**
 * A ring lying flat on the water, drawn as vanilla draws its particles: pixel frames on a quad of a fixed size, the ring
 * spreading frame by frame from the middle and breaking into dashes, its pixels never stretched. Drawn from above and below
 * alike; it never moves or falls. It is made only as big as the open water round it at its own level allows (never out over
 * a bank or a step of the water), and a ring round the float starts outside it, so it never lies over the float.
 */
public final class RingParticle extends TextureSheetParticle {
    /** Just over the surface, so the water never hides it. */
    private static final double LIFT = 0.015D;
    /** Its alpha, and the share of its life over which the last frames fade. */
    private static final float ALPHA = 0.9F;
    private static final float FADE = 0.25F;
    /** The frames' ring radius in pixels of the 16 of the sprite, smallest to largest ({@code ring_0..7}). */
    private static final float[] RADII = {2.2F, 3.0F, 3.8F, 4.6F, 5.4F, 6.1F, 6.8F, 7.5F};
    /** The least size worth drawing, and how much a ring that does not fit is shrunk at each try. */
    private static final float LEAST = 0.15F;
    private static final float SHRINK = 0.8F;
    /** How far the water's level may differ round a ring before it counts as another level (a step, a slope). */
    private static final double LEVEL = 0.06D;

    private final SpriteSet sprites;
    private final float half;
    /** The first frame drawn: the ones before it lie inside the hole left for the float. */
    private final int first;

    private RingParticle(ClientLevel level, double x, double y, double z, float size, float hole, SpriteSet sprites) {
        super(level, x, y + LIFT, z);
        this.sprites = sprites;
        size = fit(level, x, y, z, size);
        this.half = size * 0.5F;
        int start = 0;
        while (start < RADII.length - 1 && RADII[start] / 16.0F * size < hole) {
            start++;
        }
        this.first = start;
        xd = 0.0D;
        yd = 0.0D;
        zd = 0.0D;
        gravity = 0.0F;
        hasPhysics = false;
        lifetime = (int) ((14 + 12 * Math.min(size, 1.5F)) * (RADII.length - first) / RADII.length + 4 + random.nextInt(3));
        // Culled by its whole spread, not its middle.
        setSize(size, 0.1F);
        frame();
        if (half * 2.0F < LEAST || RADII[first] / 16.0F * size < hole) {
            // No room on this water for a ring that clears the float.
            remove();
        }
    }

    /** As big as {@code size} or less: the size whose edge lies on open water at the ring's level all round. */
    private static float fit(ClientLevel level, double x, double y, double z, float size) {
        float fits = size;
        while (fits >= LEAST && !fits(level, x, y, z, fits * 0.5F)) {
            fits *= SHRINK;
        }
        return fits;
    }

    private static boolean fits(ClientLevel level, double x, double y, double z, float radius) {
        for (int i = 0; i < 8; i++) {
            float angle = Mth.TWO_PI * i / 8.0F;
            double px = x + Mth.cos(angle) * radius;
            double pz = z + Mth.sin(angle) * radius;
            double there = WaterSurface.at(level, px, y + 0.05D, pz);
            if (Double.isNaN(there) || Math.abs(there - y) > LEVEL || !WaterSurface.open(level, px, y + 0.05D, pz)) {
                return false;
            }
        }
        return true;
    }

    /** The frame for its age: from its first to the last over its life. */
    private void frame() {
        int frames = RADII.length - first;
        int index = first + Math.min(frames - 1, age * frames / Math.max(1, lifetime));
        setSprite(sprites.get(index, RADII.length - 1));
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        frame();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float partialTick) {
        float life = Mth.clamp((age + partialTick) / lifetime, 0.0F, 1.0F);
        float alpha = ALPHA * Mth.clamp((1.0F - life) / FADE, 0.0F, 1.0F);
        Vec3 eye = camera.getPosition();
        float x = (float) (Mth.lerp(partialTick, xo, this.x) - eye.x);
        float y = (float) (Mth.lerp(partialTick, yo, this.y) - eye.y);
        float z = (float) (Mth.lerp(partialTick, zo, this.z) - eye.z);
        int light = getLightColor(partialTick);
        float u0 = getU0();
        float u1 = getU1();
        float v0 = getV0();
        float v1 = getV1();
        // Both windings: seen from above the water and from under it.
        corner(out, x - half, y, z - half, u0, v0, alpha, light);
        corner(out, x - half, y, z + half, u0, v1, alpha, light);
        corner(out, x + half, y, z + half, u1, v1, alpha, light);
        corner(out, x + half, y, z - half, u1, v0, alpha, light);
        corner(out, x + half, y, z - half, u1, v0, alpha, light);
        corner(out, x + half, y, z + half, u1, v1, alpha, light);
        corner(out, x - half, y, z + half, u0, v1, alpha, light);
        corner(out, x - half, y, z - half, u0, v0, alpha, light);
    }

    private void corner(VertexConsumer out, float x, float y, float z, float u, float v, float alpha, int light) {
        out.addVertex(x, y, z).setUv(u, v).setColor(rCol, gCol, bCol, alpha).setLight(light);
    }

    /**
     * Makes rings: the first speed is the size in blocks (0.6 when none is given), the second the radius of the hole left in its
     * middle (a float's), blocks; {@code y} is the water's surface.
     */
    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double size,
                double hole, double unused) {
            RingParticle ring = new RingParticle(level, x, y, z, size > 0.0D ? (float) size : 0.6F, (float) Math.max(0.0D, hole), sprites);
            return ring.isAlive() ? ring : null;
        }
    }
}
