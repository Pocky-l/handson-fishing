package com.pockyl.handson_fishing.client.rod;

import java.lang.reflect.Method;

import org.jetbrains.annotations.Nullable;

/**
 * Oculus' (Iris') hand passes, by reflection: absent without it, and then never a hand pass of its own. A shader pack draws the
 * hands twice, the solid ones first, each with its own pose and model-view matrix.
 */
final class ShaderHands {
    @Nullable
    private static final Object RENDERER;
    @Nullable
    private static final Method ACTIVE;
    @Nullable
    private static final Method SOLID;

    static {
        Object renderer = null;
        Method active = null;
        Method solid = null;
        try {
            Class<?> type = Class.forName("net.irisshaders.iris.pathways.HandRenderer");
            renderer = type.getField("INSTANCE").get(null);
            active = type.getMethod("isActive");
            solid = type.getMethod("isRenderingSolid");
        } catch (ReflectiveOperationException | LinkageError ignored) {
            renderer = null;
        }
        RENDERER = renderer;
        ACTIVE = active;
        SOLID = solid;
    }

    private ShaderHands() {
    }

    /** Whether the shader pack draws the hands now (either pass). */
    static boolean active() {
        if (RENDERER == null || ACTIVE == null) {
            return false;
        }
        try {
            return (Boolean) ACTIVE.invoke(RENDERER);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    /** Whether the shader pack draws the translucent hands now, its second pass. */
    static boolean translucentPass() {
        if (!active() || SOLID == null) {
            return false;
        }
        try {
            return !(Boolean) SOLID.invoke(RENDERER);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
