package com.pockyl.handson_fishing.registry;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import com.pockyl.handson_fishing.HandsOnFishing;

/** The fishing's own particles: registered on both sides, so the server can send them. */
public final class FishingParticles {
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES,
            HandsOnFishing.MOD_ID);

    /**
     * A flat ring spreading on the water: a float's landing, a nibble, a strike, a fish near the surface. Its first speed is its
     * size in blocks, the others are unused (a server sends it with a count of 0 and a speed of 1).
     */
    public static final RegistryObject<SimpleParticleType> RING = PARTICLES.register("ring", () -> new SimpleParticleType(false));

    private FishingParticles() {
    }

    public static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
    }
}
