package com.pockyl.handson_fishing.look;

import net.minecraft.world.item.DyeColor;

import java.util.HashMap;
import java.util.Map;

/**
 * The ramp of any colour. The sixteen dyes, and the colours a rod part starts with, have ramps tuned by hand; any other colour
 * (Aquaculture's line and bobber mix dyes as leather does) gets one by the same rule: the light shifted toward warm yellow and
 * lifted, the shadow toward cool violet and lowered, the whole softened a little.
 */
public final class DyeRamps {
    /** Aquaculture's undyed fishing line: black, worn as a dark charcoal. */
    public static final int AQUACULTURE_LINE = 0x000000;
    /** An undyed line: string, and Aquaculture's line made pale: a slightly warm monofilament. */
    public static final int UNDYED_LINE = 0xE4E1D6;
    /** Aquaculture's undyed bobber, and the float of a rod without one. */
    public static final int AQUACULTURE_BOBBER = 0xD32A2A;
    /** The float's body before it is dyed: cream, under the bobber's cap. */
    public static final int FLOAT_BODY = 0xF1E6CC;
    /** The thread bands before they are dyed. */
    public static final int THREAD_BANDS = dyeColor(DyeColor.RED);

    private static final Map<Integer, Ramp> TUNED = new HashMap<>();

    static {
        tune(DyeColor.WHITE, 0xFFFDF4, 0xEDEBE3, 0xC2C0CE);
        tune(DyeColor.ORANGE, 0xFFB65C, 0xF08A2F, 0xB4533C);
        tune(DyeColor.MAGENTA, 0xF28CD3, 0xC659B8, 0x863A8F);
        tune(DyeColor.LIGHT_BLUE, 0x92DEE9, 0x50B0D6, 0x3A72A8);
        tune(DyeColor.YELLOW, 0xFFF29C, 0xF5CF45, 0xC28F3B);
        tune(DyeColor.LIME, 0xC6E96C, 0x86C232, 0x4E8A3B);
        tune(DyeColor.PINK, 0xFFC6CA, 0xF08FAE, 0xB8628F);
        tune(DyeColor.GRAY, 0x7B8389, 0x545C63, 0x363A4A);
        tune(DyeColor.LIGHT_GRAY, 0xCECCC1, 0xA3A29E, 0x75778A);
        tune(DyeColor.CYAN, 0x5ECDBD, 0x23999C, 0x1C6477);
        tune(DyeColor.PURPLE, 0xBB7BD7, 0x8A44B5, 0x582E86);
        tune(DyeColor.BLUE, 0x7190DC, 0x4550AE, 0x2D3078);
        tune(DyeColor.BROWN, 0xBA8753, 0x8A5C38, 0x5B3A36);
        tune(DyeColor.GREEN, 0x95AF3E, 0x64801E, 0x3D5628);
        tune(DyeColor.RED, 0xE4684B, 0xB8342C, 0x7C2233);
        tune(DyeColor.BLACK, 0x4B4A56, 0x2C2C33, 0x1A1826);
        TUNED.put(AQUACULTURE_LINE, new Ramp(0x504E54, 0x333137, 0x201E28));
        TUNED.put(AQUACULTURE_BOBBER, new Ramp(0xF46C4E, 0xD3352E, 0x92253B));
        TUNED.put(FLOAT_BODY, new Ramp(0xFFF8E7, 0xF1E6CC, 0xCAB8A7));
    }

    private DyeRamps() {
    }

    /** The ramp of a 0xRRGGBB colour: tuned when it is one of a single dye or a part's own, else by the rule. */
    public static Ramp of(int rgb) {
        Ramp tuned = TUNED.get(rgb & 0xFFFFFF);
        return tuned != null ? tuned : computed(rgb & 0xFFFFFF);
    }

    /** The colour leather and Aquaculture's line and bobber get from one dye on an undyed item. */
    public static int dyeColor(DyeColor dye) {
        // The same float maths as DyeableLeatherItem.dyeArmor, so that the key matches what the item really carries.
        float[] parts = dye.getTextureDiffuseColors();
        int red = (int) (parts[0] * 255.0F);
        int green = (int) (parts[1] * 255.0F);
        int blue = (int) (parts[2] * 255.0F);
        return red << 16 | green << 8 | blue;
    }

    /** The ramp by the rule alone, for any colour. */
    public static Ramp computed(int rgb) {
        float[] hsl = hsl(rgb);
        float hue = hsl[0];
        float saturation = hsl[1];
        float lightness = hsl[2];
        boolean grey = saturation < 0.08F;
        float baseSaturation = saturation * 0.9F;
        int base = rgb(hue, baseSaturation, lightness);
        // A grey has no hue to shift: the light gets a touch of warmth and the shadow of violet instead.
        float lightHue = grey ? 45.0F : towards(hue, 50.0F, 12.0F);
        float lightSaturation = grey ? 0.08F : baseSaturation * 0.95F;
        float lightLightness = Math.min(0.97F, lightness + Math.max(0.10F, (1.0F - lightness) * 0.32F));
        float shadowHue = grey ? 255.0F : towards(hue, 265.0F, 16.0F);
        float shadowSaturation = grey ? 0.10F : Math.min(1.0F, baseSaturation * 1.08F + 0.03F);
        float shadowLightness = lightness * (lightness < 0.15F ? 0.6F : 0.66F);
        return new Ramp(rgb(lightHue, lightSaturation, lightLightness), base, rgb(shadowHue, shadowSaturation, shadowLightness));
    }

    private static void tune(DyeColor dye, int light, int base, int shadow) {
        TUNED.put(dyeColor(dye), new Ramp(light, base, shadow));
    }

    /** {@code hue} moved toward {@code target} the short way round, by at most {@code most} degrees. */
    private static float towards(float hue, float target, float most) {
        float difference = ((target - hue) % 360.0F + 540.0F) % 360.0F - 180.0F;
        float moved = hue + Math.max(-most, Math.min(most, difference));
        return (moved % 360.0F + 360.0F) % 360.0F;
    }

    private static float[] hsl(int rgb) {
        float red = (rgb >> 16 & 0xFF) / 255.0F;
        float green = (rgb >> 8 & 0xFF) / 255.0F;
        float blue = (rgb & 0xFF) / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float lightness = (max + min) / 2.0F;
        float delta = max - min;
        if (delta < 1.0e-6F) {
            return new float[]{0.0F, 0.0F, lightness};
        }
        float saturation = delta / (1.0F - Math.abs(2.0F * lightness - 1.0F));
        float hue;
        if (max == red) {
            hue = 60.0F * (((green - blue) / delta) % 6.0F);
        } else if (max == green) {
            hue = 60.0F * ((blue - red) / delta + 2.0F);
        } else {
            hue = 60.0F * ((red - green) / delta + 4.0F);
        }
        return new float[]{(hue + 360.0F) % 360.0F, Math.min(1.0F, saturation), lightness};
    }

    private static int rgb(float hue, float saturation, float lightness) {
        float chroma = (1.0F - Math.abs(2.0F * lightness - 1.0F)) * saturation;
        float second = chroma * (1.0F - Math.abs((hue / 60.0F) % 2.0F - 1.0F));
        float match = lightness - chroma / 2.0F;
        float[] channels = switch ((int) (hue / 60.0F) % 6) {
            case 0 -> new float[]{chroma, second, 0};
            case 1 -> new float[]{second, chroma, 0};
            case 2 -> new float[]{0, chroma, second};
            case 3 -> new float[]{0, second, chroma};
            case 4 -> new float[]{second, 0, chroma};
            default -> new float[]{chroma, 0, second};
        };
        return channel(channels[0] + match) << 16 | channel(channels[1] + match) << 8 | channel(channels[2] + match);
    }

    private static int channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255.0F)));
    }
}
