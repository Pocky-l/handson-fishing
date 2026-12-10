package com.pockyl.handson_fishing.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/**
 * Immersive Fishing, optional and never compiled against: its HUD, zoom and edges follow the hook it sees ({@link CameraHook});
 * what it reads from vanilla's packets and thrown items, which our fishing has none of, is told to it here, by reflection: a fish on
 * its way to the hook, and the catch for its card. A version that changed goes without these two. Client only.
 */
public final class ImmersiveFishing {
    public static final String MOD_ID = "immersivefishing";
    private static final String PACKAGE = "dev.vitral.immersivefishing.";

    private ImmersiveFishing() {
    }

    public static boolean loaded() {
        return Api.LOADED;
    }

    /** A fish is at the hook or coming to it: the view leans in. */
    static void approaching(Vec3 hook) {
        Api api = Api.get();
        if (api == null) {
            return;
        }
        try {
            api.particleNear.invoke(null, hook.x, hook.y, hook.z);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Api.fail(e);
        }
    }

    /** The catch is out of the water: its card, by the rarity it gives the item, as its config has it. */
    static void caught(ItemStack stack) {
        Api api = Api.get();
        if (api == null || stack.isEmpty()) {
            return;
        }
        try {
            if (!api.celebrate.get()) {
                return;
            }
            Minecraft minecraft = Minecraft.getInstance();
            Object tier = null;
            if (ModList.get().isLoaded(Starcatcher.MOD_ID)) {
                Object rarity = api.starcatcherRarity.invoke(null, stack, minecraft.level);
                tier = rarity == null ? null : api.starcatcherTier.invoke(null, rarity);
            }
            if (tier == null) {
                tier = api.classify.invoke(null, stack);
            }
            api.start.invoke(null, minecraft, stack.copy(), tier, api.theme.get());
        } catch (ReflectiveOperationException | RuntimeException e) {
            Api.fail(e);
        }
    }

    private record Api(Method particleNear, Method classify, Method start, Method starcatcherRarity, Method starcatcherTier,
            ForgeConfigSpec.BooleanValue celebrate, ForgeConfigSpec.EnumValue<?> theme) {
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
                    Class<?> celebration = Class.forName(PACKAGE + "Celebration");
                    Class<?> tier = Class.forName(PACKAGE + "Celebration$Tier");
                    Class<?> theme = Class.forName(PACKAGE + "Celebration$Theme");
                    Class<?> starcatcher = Class.forName(PACKAGE + "StarcatcherCompat");
                    api = new Api(method(Class.forName(PACKAGE + "Fishing"), "particleNear", double.class, double.class, double.class),
                            method(celebration, "classify", ItemStack.class),
                            method(celebration, "start", Minecraft.class, ItemStack.class, tier, theme),
                            method(starcatcher, "rarity", ItemStack.class, Level.class), method(starcatcher, "tier", String.class),
                            (ForgeConfigSpec.BooleanValue) config("CELEBRATE"), (ForgeConfigSpec.EnumValue<?>) config("THEME"));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    fail(e);
                }
            }
            return api;
        }

        private static Method method(Class<?> type, String name, Class<?>... parameters) throws ReflectiveOperationException {
            Method method = type.getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            return method;
        }

        private static Object config(String name) throws ReflectiveOperationException {
            var field = Class.forName(PACKAGE + "Config").getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        }

        static void fail(Throwable cause) {
            broken = true;
            LogUtils.getLogger().warn("Immersive Fishing has changed: its approach zoom and catch card stay off on our rod", cause);
        }
    }
}
