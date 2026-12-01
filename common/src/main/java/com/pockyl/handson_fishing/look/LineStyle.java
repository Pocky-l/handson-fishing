package com.pockyl.handson_fishing.look;

/**
 * How a kind of line is drawn over its colour's ramp: Aquaculture's plain line in the base tone, silk one tone lighter, braided
 * alternating light and shadow every pixel, glow in the base tone at full brightness.
 */
public enum LineStyle {
    PLAIN,
    SILK,
    BRAIDED,
    GLOW;

    /** The tone of the line's {@code index}-th pixel along it. */
    public int tone(Ramp ramp, int index) {
        return switch (this) {
            case SILK -> ramp.light();
            case BRAIDED -> (index & 1) == 0 ? ramp.light() : ramp.shadow();
            default -> ramp.base();
        };
    }

    /** Whether the line ignores the world's light. */
    public boolean fullBright() {
        return this == GLOW;
    }

    /** Whether the tone changes along the line, so it is drawn a pixel at a time. */
    public boolean alternates() {
        return this == BRAIDED;
    }
}
