package com.pockyl.handson_fishing.look;

/**
 * A colour as the rod's dyed parts wear it: three tones, a warm light, the base and a cool shadow. Every dyed part is drawn in
 * these three, never as one grey texture multiplied by the colour, which turns most colours muddy.
 */
public record Ramp(int light, int base, int shadow) {
    public static final int LIGHT = 0;
    public static final int BASE = 1;
    public static final int SHADOW = 2;

    /** The tone {@link #LIGHT}, {@link #BASE} or {@link #SHADOW}, as 0xRRGGBB. */
    public int tone(int index) {
        return switch (index) {
            case LIGHT -> light;
            case SHADOW -> shadow;
            default -> base;
        };
    }
}
