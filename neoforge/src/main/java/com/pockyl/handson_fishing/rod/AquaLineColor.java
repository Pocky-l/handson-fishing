package com.pockyl.handson_fishing.rod;

/**
 * Aquaculture's fishing line is black until dyed, which reads as a dark scratch against water and sky on our rods. An undyed
 * line is a light monofilament instead: on the rod, in the water and in a slot. Dyed lines keep their colour. On 1.21.1 the
 * line's colour before dyeing lives in its colour handler: {@code RodModels.registerItemColors} replaces Aquaculture's.
 */
public final class AquaLineColor {
    /** A pale, slightly warm monofilament. */
    public static final int UNDYED = 0xE4E1D6;

    private AquaLineColor() {
    }
}
