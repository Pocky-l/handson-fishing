package com.pockyl.handson_fishing.look;

/**
 * Where things are on the rod, in model pixels of the rod's frame: the rod along +Y with the butt at 0, about x 8, z 8, in three
 * sections (the 2 px handle up to y 10, the 1.6 px middle up to y 19.6, the 1.24 px tip up to y 28.82), the reel and the line
 * on the -Z side. Every rod shares it, so every part fits every rod.
 */
public final class RodLayout {
    /** The line from where it leaves the reel, under both guides, to the tip (its -Z face at the top). */
    public static final float[][] LINE_PATH = {
            {8.0F, 12.0F, 4.0F},
            {8.0F, 14.5F, 5.7F},
            {8.0F, 20.5F, 6.15F},
            {8.0F, 28.82F, 7.38F},
    };
    /** Where the line leaves the rod. */
    public static final float[] TIP = LINE_PATH[LINE_PATH.length - 1];
    /** How far the float hangs under the tip when the rod is not cast. */
    public static final float FLOAT_DROP = 5.0F;
    /** How far the hook hangs under the float. */
    public static final float HOOK_DROP = 3.0F;
    /** The attach point of the float, hook and bait models: each is drawn in its own frame around (8, 8, 8). */
    public static final float ATTACH = 8.0F;
    /** How wide the line is: one pixel. */
    public static final float LINE_WIDTH = 1.0F;

    private RodLayout() {
    }
}
