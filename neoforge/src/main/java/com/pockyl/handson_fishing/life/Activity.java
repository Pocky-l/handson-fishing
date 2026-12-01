package com.pockyl.handson_fishing.life;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * How lively the fish are now, one rule for every kind: as by day at 1, slower at night, most at dawn and dusk, and astir in the
 * minutes before rain. Gulps, feeding, leaps and hunts come this many times as often.
 */
public final class Activity {
    /** Sunrise and sunset in day ticks, and how far either side of them the fish are astir. */
    private static final int DAWN = 23500;
    private static final int DUSK = 12500;
    private static final int TWILIGHT = 1800;
    /** At most this many times as lively at the height of dawn or dusk. */
    private static final float TWILIGHT_GAIN = 2.0F;
    private static final float NIGHT = 0.7F;
    /** How long before rain the fish feel it, ticks, and how much livelier they are then. */
    private static final int BEFORE_RAIN = 6000;
    private static final float RAIN_COMING = 2.0F;
    private static final float RAINING = 1.3F;

    private Activity() {
    }

    public static float of(ServerLevel level) {
        if (!level.dimensionType().hasSkyLight()) {
            return 1.0F;
        }
        int day = (int) (level.getOverworldClockTime() % 24000L);
        boolean night = day > 13500 && day < 22500;
        float twilight = Math.max(near(day, DAWN), near(day, DUSK));
        float time = (night ? NIGHT : 1.0F) + TWILIGHT_GAIN * twilight;
        return time * weather(level);
    }

    /** 1 at {@code peak}, falling smoothly to 0 at {@link #TWILIGHT} either side of it (the day wraps round). */
    private static float near(int day, int peak) {
        int off = Math.abs(day - peak);
        off = Math.min(off, 24000 - off);
        if (off >= TWILIGHT) {
            return 0.0F;
        }
        float t = 1.0F - (float) off / TWILIGHT;
        return t * t * (3.0F - 2.0F * t);
    }

    private static float weather(ServerLevel level) {
        if (level.isRaining()) {
            return RAINING;
        }
        net.minecraft.world.level.saveddata.WeatherData data = level.getServer().getWeatherData();
        // A clear spell set by a command holds the rain off: its rain clock then means nothing.
        boolean comes = data.getClearWeatherTime() <= 0 && data.getRainTime() > 0 && data.getRainTime() < BEFORE_RAIN;
        return comes ? RAIN_COMING : 1.0F;
    }
}
