package com.pockyl.handson_fishing.rod;

import net.minecraft.sounds.SoundEvent;
import org.jetbrains.annotations.Nullable;

/**
 * What a hook does to the fishing beyond its stats: ours, or one of Aquaculture's read through its own hook type.
 *
 * @param name          the hook's models' name, {@code item/rod/hook/<name>}; our iron and gold hooks share Aquaculture's
 * @param doubleCatch   the chance that a second catch comes up with the first (Aquaculture's double hook)
 * @param minCatchable  the shortest strike window in ticks; 0 with {@code maxCatchable}: the usual window
 * @param maxCatchable  the longest strike window in ticks
 * @param catchSound    the sound rung at the take (Aquaculture's note hook), null without one
 */
public record HookKind(String name, double doubleCatch, int minCatchable, int maxCatchable, @Nullable SoundEvent catchSound) {
    /** No hook on: the empty one, also while a spoon takes the line's end. */
    public static final HookKind NONE = new HookKind("", 0.0D, 0, 0, null);
    /** Ours: the first rod's, carved from a bone. */
    public static final HookKind BONE = plain("bone");
    public static final HookKind IRON = plain("iron");
    public static final HookKind GOLD = plain("gold");

    private static HookKind plain(String name) {
        return new HookKind(name, 0.0D, 0, 0, null);
    }

    public boolean isNone() {
        return name.isEmpty();
    }
}
