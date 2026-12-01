package com.pockyl.handson_fishing.port;

import java.util.function.Consumer;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

/**
 * 1.21.1 line: the item tag of 1.20.1 is the {@code custom_data} component. Our own compounds sit in it under the same keys
 * as the 1.20.1 tag had them, so the code reading them stays the same.
 */
public final class StackData {
    private StackData() {
    }

    /** The stack's whole custom data, to read only; empty when it has none. */
    public static CompoundTag root(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
    }

    /** Whether the stack carries any custom data (1.20.1's {@code hasTag}). */
    public static boolean any(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_DATA);
    }

    /** The compound under {@code key}, to read only; null when there is none (1.20.1's {@code getTagElement}). */
    @Nullable
    public static CompoundTag get(ItemStack stack, String key) {
        CompoundTag root = root(stack);
        return root.contains(key, Tag.TAG_COMPOUND) ? root.getCompound(key) : null;
    }

    /** Changes the compound under {@code key}, made when missing (1.20.1's {@code getOrCreateTagElement}). */
    public static void edit(ItemStack stack, String key, Consumer<CompoundTag> edit) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            CompoundTag own = root.contains(key, Tag.TAG_COMPOUND) ? root.getCompound(key) : new CompoundTag();
            edit.accept(own);
            root.put(key, own);
        });
    }

    /** Changes the whole custom data (1.20.1's {@code getOrCreateTag}). */
    public static void editRoot(ItemStack stack, Consumer<CompoundTag> edit) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, edit);
    }
}
