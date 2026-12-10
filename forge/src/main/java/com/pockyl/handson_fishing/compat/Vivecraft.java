package com.pockyl.handson_fishing.compat;

import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/**
 * Vivecraft (VR), optional and never compiled against: its client API is reached by reflection ({@code VRClientAPI}, 1.3.0+).
 * In VR the level and the hands are drawn once for each eye, so a point kept on the screen in one eye's pass is not where the
 * other eye sees it. Client only.
 */
public final class Vivecraft {
    public static final String MOD_ID = "vivecraft";

    private Vivecraft() {
    }

    /** Whether the player plays in VR now (the headset on and Vivecraft's VR switched on). */
    public static boolean vrActive() {
        Api api = Api.get();
        if (api == null) {
            return false;
        }
        try {
            return (boolean) api.isVRActive.invoke(api.instance);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Api.broken = true;
            return false;
        }
    }

    private record Api(Object instance, Method isVRActive) {
        private static final boolean LOADED = ModList.get().isLoaded(MOD_ID);
        @Nullable
        private static Api api;
        private static boolean broken;

        @Nullable
        static Api get() {
            if (!LOADED || broken) {
                return null;
            }
            if (api == null) {
                try {
                    Class<?> type = Class.forName("org.vivecraft.api.client.VRClientAPI");
                    Object instance = type.getMethod("instance").invoke(null);
                    api = new Api(instance, type.getMethod("isVRActive"));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    // An older Vivecraft without the API: the line is kept as without VR.
                    broken = true;
                    return null;
                }
            }
            return api;
        }
    }
}
