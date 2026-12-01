package com.pockyl.handson_fishing.look;

/**
 * The tint indices of the composed rod model: three per dyed colour (light, base, shadow, {@link Ramp}). Each part model counts
 * its own from 0; the composition moves them here.
 */
public final class RodTints {
    /** The line: the coil on the reel, the line of the icon. */
    public static final int LINE = 0;
    /** The float's cap: the bobber's own colour. */
    public static final int CAP = 3;
    /** The float's body. */
    public static final int BODY = 6;
    /** The four thread bands on the blank. */
    public static final int BANDS = 9;
    /** The grip's wrap. */
    public static final int GRIP = 12;
    /** How many there are. */
    public static final int COUNT = 15;

    private RodTints() {
    }
}
