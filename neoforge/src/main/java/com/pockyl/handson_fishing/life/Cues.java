package com.pockyl.handson_fishing.life;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.registry.FishingParticles;

/**
 * What the player sees and hears of the fish's life, sent from the server to the players near it: the pixel rings of the float's
 * water, vanilla's bubbles, splashes and silt, a soft bloop. Particles go as far as a fish's signs are seen ({@link #SEEN}), past
 * vanilla's 32 blocks, so a leap across a lake shows.
 */
final class Cues {
    /** How far the particles go, blocks: as far as vanilla tracks a fish. */
    private static final double SEEN = 64.0D;
    private static final double VANILLA = 32.0D;

    private Cues() {
    }

    /** Vanilla's particles sent to every player within {@link #SEEN}, forced past vanilla's own 32 blocks. */
    private static <T extends ParticleOptions> void send(ServerLevel level, T type, double x, double y, double z, int count, double dx,
                                                         double dy, double dz, double speed) {
        for (ServerPlayer player : level.players()) {
            double distance = player.distanceToSqr(x, y, z);
            if (distance < SEEN * SEEN) {
                level.sendParticles(player, type, distance > VANILLA * VANILLA, false, x, y, z, count, dx, dy, dz, speed);
            }
        }
    }

    /** A ring on the water at {@code x, z}, the surface at {@code surface}, {@code size} blocks across at most. */
    static void ring(ServerLevel level, double x, double surface, double z, double size) {
        // Count 0: the speeds are the ring's own numbers (its size, no hole), as the tackle sends them.
        send(level, FishingParticles.RING.get(), x, surface, z, 0, size, 0.0D, 0.0D, 1.0D);
    }

    /** A mouth touching the surface: a small ring, a bloop, two or three bubbles bursting and a few under it. */
    static void gulp(ServerLevel level, Vec3 mouth, double surface, float size) {
        RandomSource random = level.getRandom();
        ring(level, mouth.x, surface, mouth.z, 0.35D + 0.15D * size + random.nextDouble() * 0.1D);
        send(level, ParticleTypes.BUBBLE_POP, mouth.x, surface + 0.02D, mouth.z, 2 + random.nextInt(2), 0.08D, 0.0D, 0.08D, 0.0D);
        send(level, ParticleTypes.BUBBLE, mouth.x, surface - 0.2D, mouth.z, 3, 0.08D, 0.05D, 0.08D, 0.02D);
        float pitch = 1.5F - 0.25F * Math.min(size, 2.0F) + random.nextFloat() * 0.2F;
        level.playSound(null, mouth.x, surface, mouth.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.NEUTRAL, 0.55F, pitch);
    }

    /** One more sip of air while a fish hangs at the surface: a smaller ring, a soft bloop, a bubble or two bursting. */
    static void sip(ServerLevel level, Vec3 mouth, double surface, float size) {
        RandomSource random = level.getRandom();
        ring(level, mouth.x, surface, mouth.z, 0.22D + 0.1D * size + random.nextDouble() * 0.06D);
        send(level, ParticleTypes.BUBBLE_POP, mouth.x, surface + 0.02D, mouth.z, 1 + random.nextInt(2), 0.05D, 0.0D, 0.05D, 0.0D);
        float pitch = 1.6F - 0.25F * Math.min(size, 2.0F) + random.nextFloat() * 0.25F;
        level.playSound(null, mouth.x, surface, mouth.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.NEUTRAL, 0.3F, pitch);
    }

    /** A fish nipping at food floating on the water: a small ring, a splash drop or two, a soft smack. */
    static void nip(ServerLevel level, Vec3 at, double surface, float size) {
        RandomSource random = level.getRandom();
        ring(level, at.x, surface, at.z, 0.25D + 0.12D * size + random.nextDouble() * 0.08D);
        send(level, ParticleTypes.SPLASH, at.x, surface + 0.05D, at.z, 2 + random.nextInt(2), 0.06D, 0.0D, 0.06D, 0.05D);
        float pitch = 1.7F - 0.3F * Math.min(size, 2.0F) + random.nextFloat() * 0.2F;
        level.playSound(null, at.x, surface, at.z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.NEUTRAL, 0.35F, pitch);
    }

    /** A peck at the bottom:a puff of the bed's silt and a couple of bubbles setting off up. */
    static void peck(ServerLevel level, Vec3 mouth, double floor, BlockState bed) {
        if (bed.getRenderShape() != RenderShape.INVISIBLE) {
            send(level, new BlockParticleOption(ParticleTypes.BLOCK, bed), mouth.x, floor + 0.08D, mouth.z, 6, 0.15D, 0.04D, 0.15D,
                    0.05D);
        }
        RandomSource random = level.getRandom();
        for (int i = 0; i < 2; i++) {
            // Count 0: the speeds are the bubble's own way, straight up.
            // 26.4.1 line: the bubble's options carry a pop chance; none, as before (the bursts are sent apart).
            send(level, new net.minecraft.core.particles.BubbleColumnUpParticleOptions(0.0F), mouth.x + (random.nextDouble() - 0.5D) * 0.15D, mouth.y + 0.1D,
                    mouth.z + (random.nextDouble() - 0.5D) * 0.15D, 0, 0.0D, 0.05D + random.nextDouble() * 0.05D, 0.0D, 1.0D);
        }
    }

    /** Bubbles from a fish below reaching the surface: they burst, now and then with a small ring. */
    static void bubblesUp(ServerLevel level, double x, double surface, double z) {
        RandomSource random = level.getRandom();
        send(level, ParticleTypes.BUBBLE_POP, x, surface + 0.02D, z, 2 + random.nextInt(2), 0.15D, 0.0D, 0.15D, 0.0D);
        if (random.nextBoolean()) {
            ring(level, x, surface, z, 0.25D + random.nextDouble() * 0.1D);
        }
        level.playSound(null, x, surface, z, SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, SoundSource.NEUTRAL, 0.2F,
                1.6F + random.nextFloat() * 0.3F);
    }

    /** A fish breaking out of the water in a leap: a ring and a burst of spray (its fall back is vanilla's own splash). */
    static void leapOut(ServerLevel level, Vec3 at, double surface, float size) {
        ring(level, at.x, surface, at.z, 0.55D + 0.25D * size);
        send(level, ParticleTypes.SPLASH, at.x, surface + 0.05D, at.z, 6 + (int) (4 * size), 0.15D * size, 0.0D, 0.15D * size,
                0.1D);
        level.playSound(null, at.x, surface, at.z, SoundEvents.FISH_SWIM, SoundSource.NEUTRAL, 0.7F, 1.3F - 0.15F * Math.min(size, 2.0F));
    }

    /** Where a leaping fish fell back in. */
    static void leapIn(ServerLevel level, Vec3 at, double surface, float size) {
        ring(level, at.x, surface, at.z, 0.7D + 0.35D * size);
    }

    /** A predator striking into a school just under the surface: a swirl breaks it. */
    static void strike(ServerLevel level, Vec3 at, double surface, float size) {
        ring(level, at.x, surface, at.z, 0.8D + 0.3D * size);
        send(level, ParticleTypes.SPLASH, at.x, surface + 0.05D, at.z, 8, 0.3D, 0.0D, 0.3D, 0.1D);
        level.playSound(null, at.x, surface, at.z, SoundEvents.FISH_SWIM, SoundSource.NEUTRAL, 0.9F, 0.8F);
    }
}
