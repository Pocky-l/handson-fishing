package com.pockyl.handson_fishing.client.journal;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.util.Mth;

/**
 * How the journal's cord is now: tied round the shut book, or loose and hanging. It lags behind the cover it hangs on and swings out,
 * on one spring for the whole cord; {@link JournalBody} bends its links by it.
 */
final class Cord {
    /** Seconds to come undone, and to tie itself again. */
    private static final float UNTIES = 0.2F;
    private static final float STIFFNESS = 70.0F;
    private static final float DAMPING = 5.0F;
    /** How hard the turning cover pulls it along. */
    private static final float PULL = 10.0F;
    private static final float MOST = 0.5F;
    /** It never hangs quite still: how far it stirs, radians, and how fast. */
    private static final float STIR = 0.02F;
    private static final float STIR_SPEED = 1.1F;
    private static final float LONGEST_STEP = 0.05F;

    private float loose;
    private float swing;
    private float speed;
    private float coverWas;
    private float time;

    /** Once a frame; {@code openness}: how far the book is open, 0 to 1. */
    void step(float deltaSeconds, boolean untied, float openness) {
        float dt = Math.min(deltaSeconds, LONGEST_STEP);
        time += dt;
        loose = Clamp.clamp(loose + (untied ? dt : -dt) / UNTIES, 0.0F, 1.0F);
        speed += (openness - coverWas) * PULL - (STIFFNESS * swing + DAMPING * speed) * dt;
        coverWas = openness;
        swing = Clamp.clamp(swing + speed * dt, -MOST, MOST);
    }

    /** 0 tied, 1 hanging. */
    float loose() {
        return loose;
    }

    /** How far the free end is swung aside, radians. */
    float swing() {
        return loose * (swing + STIR * Mth.sin(time * STIR_SPEED));
    }
}
