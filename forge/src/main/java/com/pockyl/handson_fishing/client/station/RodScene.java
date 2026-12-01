package com.pockyl.handson_fishing.client.station;

/**
 * Where the rod's scene ({@code diegesis/scenes/rod.json}) puts things, as code needs them. The rod lies at (8, 8, 8), turned -60
 * degrees about z, at 0.42 scale ({@code rod_frame}, which the player turns and sizes), rolled -45 degrees about its length
 * ({@code rod}); untouched, its tip (model (8, 27, 7.5)) lands here, in scene pixels.
 */
final class RodScene {
    static final float TIP_X = 13.0F;
    static final float TIP_Y = 10.7F;
    static final float TIP_Z = 7.85F;
    /** The rod's size in the scene. */
    static final float SCALE = 0.42F;

    private RodScene() {
    }
}
