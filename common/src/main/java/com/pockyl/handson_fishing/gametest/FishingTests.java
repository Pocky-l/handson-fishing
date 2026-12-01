package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.Ramp;

import java.awt.Color;

/** The game tests that need no loader API; {@code ModGameTests} runs them. */
public final class FishingTests {
    private FishingTests() {
    }

    /** The mod starts next to Diegesis and Aquaculture, which it needs. */
    public static void modLoads(GameTestHelper helper) {
        if (!HandsOnFishing.has("diegesis") || !HandsOnFishing.has("aquaculture")) {
            helper.fail("Diegesis or Aquaculture is not loaded");
        }
        helper.succeed();
    }

    /**
     * Every dye has its own ramp, a mixed colour gets one by the rule, and every ramp reads as light, base and shadow: the light
     * brighter and warmer, the shadow darker and cooler.
     */
    public static void dyeRamps(GameTestHelper helper) {
        for (DyeColor dye : DyeColor.values()) {
            Ramp tuned = DyeRamps.of(DyeRamps.dyeColor(dye));
            if (tuned.equals(DyeRamps.computed(DyeRamps.dyeColor(dye)))) {
                helper.fail("No tuned ramp for " + dye.getName());
            }
            check(helper, tuned, dye.getName());
        }
        int[] mixed = {0x3F76E4, 0x8A2BE2, 0x2E8B57, 0xFFD700, 0x7F7F7F, 0x101010, 0xF0F0F0, 0xC0392B};
        for (int rgb : mixed) {
            Ramp ramp = DyeRamps.of(rgb);
            if (!ramp.equals(DyeRamps.computed(rgb))) {
                helper.fail(String.format("A mixed colour %06X has a tuned ramp", rgb));
            }
            check(helper, ramp, String.format("%06X", rgb));
        }
        check(helper, DyeRamps.of(DyeRamps.AQUACULTURE_LINE), "Aquaculture's line");
        check(helper, DyeRamps.of(DyeRamps.AQUACULTURE_BOBBER), "Aquaculture's bobber");
        check(helper, DyeRamps.of(DyeRamps.FLOAT_BODY), "the float's body");
        helper.succeed();
    }

    private static void check(GameTestHelper helper, Ramp ramp, String what) {
        if (!(luma(ramp.light()) > luma(ramp.base()) && luma(ramp.base()) > luma(ramp.shadow()))) {
            helper.fail(String.format("The ramp of %s is not light, base, shadow: %06X %06X %06X", what, ramp.light(), ramp.base(),
                    ramp.shadow()));
        }
        // Warm light, cool shadow: the light's hue nearer yellow than the base's, the shadow's nearer violet. Greys have no hue to turn.
        if (saturation(ramp.base()) > 0.12F && (distance(hue(ramp.light()), 50.0F) > distance(hue(ramp.base()), 50.0F) + 3.0F
                || distance(hue(ramp.shadow()), 265.0F) > distance(hue(ramp.base()), 265.0F) + 3.0F)) {
            helper.fail(String.format("The ramp of %s does not turn warm in the light and cool in the shadow: %06X %06X %06X", what,
                    ramp.light(), ramp.base(), ramp.shadow()));
        }
    }

    private static float distance(float hue, float target) {
        float difference = Math.abs(hue - target) % 360.0F;
        return Math.min(difference, 360.0F - difference);
    }

    private static float hue(int rgb) {
        return Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null)[0] * 360.0F;
    }

    private static float saturation(int rgb) {
        return Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null)[1];
    }

    private static float luma(int rgb) {
        return 0.299F * (rgb >> 16 & 0xFF) + 0.587F * (rgb >> 8 & 0xFF) + 0.114F * (rgb & 0xFF);
    }
}
