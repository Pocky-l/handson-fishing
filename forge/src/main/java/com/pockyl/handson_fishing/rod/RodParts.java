package com.pockyl.handson_fishing.rod;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.StardewFishing;
import com.pockyl.handson_fishing.compat.tide.TideTackle;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.LineStyle;
import com.pockyl.handson_fishing.look.Ramp;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.look.RodTints;

/**
 * What a rod carries, as its look needs it: the blank's material, the reel, whether a line and a bobber are on, the hook and
 * the bait, and the colours of the line, the float's cap (the bobber), the float's body and the thread bands.
 *
 * <p>Our rod shows only what was put on it. The retired rods (Aquaculture's and vanilla's, still in old worlds) keep the full
 * look of phase 1: a wooden reel, a line and the float whatever their slots hold.
 *
 * @param skin        the blank's skin ({@link RodSkins}), null for a bare blank
 * @param reel        the kind of reel on it ({@code wooden}), as its models are named; null without one
 * @param line        whether a line is on (always for a retired rod)
 * @param bobber      whether a bobber is on (always for a retired rod: the default float)
 * @param hook        the name of the hook on it ({@link HookKind#name}), null without one
 * @param bait        the bait on the hook, null without one
 * @param lineColor   the line's colour, Aquaculture's black without a line
 * @param bobberColor the float's cap: the bobber's colour, Aquaculture's red without one
 * @param floatKind   the float's models' name ({@link FloatItem#kindOf}), the classic without a bobber
 * @param lineStyle   how the line is drawn ({@link LineItem#styleOf}), plain without a line
 * @param lure        the spoon at the line's end by its metal ({@link SpoonItem#metalOf}), null without one; with one the float,
 *                    the hook and the bait are not drawn
 * @param lureColor   the spoon's painted back
 */
public record RodParts(RodMaterial material, @Nullable String skin, @Nullable String reel, boolean line, boolean bobber,
                       @Nullable String hook, @Nullable Item bait,
                       int lineColor, int bobberColor, int floatBody, int bands, String floatKind, LineStyle lineStyle,
                       @Nullable String lure, int lureColor) {
    /** Where a rod keeps its tackle ({@link RodTackle}). */
    public static final String INVENTORY = RodTackle.INVENTORY;
    /** The reel a retired rod shows. */
    private static final String RETIRED_REEL = "wooden";

    /** Nothing in the tackle slots. */
    private static final RodParts NO_TACKLE = new RodParts(RodMaterial.WOODEN, null, null, false, false, null, null, DyeRamps.AQUACULTURE_LINE,
            DyeRamps.AQUACULTURE_BOBBER, DyeRamps.FLOAT_BODY, DyeRamps.THREAD_BANDS, FloatItem.DEFAULT_KIND, LineStyle.PLAIN, null,
            0xFFFFFF);
    /** By the tackle tag itself: a new one is written whenever the tackle changes, and a stack from the network has its own. */
    private static final Cache<CompoundTag, RodParts> READ = CacheBuilder.newBuilder().weakKeys().maximumSize(512).build();
    /** The lure on a rod, by its tag, read once per change as the tackle is. */
    private static final Cache<CompoundTag, ItemStack> LURES = CacheBuilder.newBuilder().weakKeys().maximumSize(128).build();

    /** A retired rod of this material with nothing put on it. */
    public static RodParts plain(RodMaterial material) {
        return NO_TACKLE.on(material, null, RETIRED_REEL, true);
    }

    /** What the stack carries; null when it is no rod. Cheap enough for every frame: the tackle is read once per change. */
    @Nullable
    public static RodParts of(ItemStack stack) {
        boolean ours = stack.getItem() instanceof RodItem;
        RodMaterial material = ours ? RodData.material(stack) : RetiredRods.material(stack.getItem());
        if (material == null) {
            return null;
        }
        RodParts tackle = tackle(stack);
        if (!ours) {
            return tackle.on(material, null, RETIRED_REEL, true);
        }
        RodParts parts = tackle.on(material, RodData.skin(stack), RodData.reelKind(stack), false);
        CompoundTag lure = RodData.lureTag(stack);
        if (lure == null) {
            return parts;
        }
        ItemStack spoon = LURES.getIfPresent(lure);
        if (spoon == null) {
            spoon = ItemStack.of(lure);
            LURES.put(lure, spoon);
        }
        return parts.withLure(spoon);
    }

    /** The tackle slots of the stack (ours, or a retired Aquaculture rod's), the material and reel left to the caller. */
    private static RodParts tackle(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(INVENTORY, Tag.TAG_COMPOUND)) {
            return NO_TACKLE;
        }
        CompoundTag tackle = tag.getCompound(INVENTORY);
        RodParts parts = READ.getIfPresent(tackle);
        if (parts == null) {
            parts = read(stack);
            READ.put(tackle, parts);
        }
        return parts;
    }

    /** Reads the tackle slots. */
    private static RodParts read(ItemStack stack) {
        var slots = RodTackle.slots(stack);
        HookKind hook = Tackle.hook(slots.getStackInSlot(RodTackle.HOOK));
        ItemStack bait = slots.getStackInSlot(RodTackle.BAIT);
        ItemStack line = slots.getStackInSlot(RodTackle.LINE);
        ItemStack bobber = slots.getStackInSlot(RodTackle.BOBBER);
        return new RodParts(RodMaterial.WOODEN, null, null, !line.isEmpty(), !bobber.isEmpty(), hook.isNone() ? null : hook.name(),
                bait.isEmpty() ? null : bait.getItem(), lineColorOf(line),
                bobberColorOf(bobber),
                DyeRamps.FLOAT_BODY, DyeRamps.THREAD_BANDS, FloatItem.kindOf(bobber), LineItem.styleOf(line), null, 0xFFFFFF);
    }

    /** These parts on a rod of {@code material} in {@code skin} with {@code reel}; {@code full}: a retired rod, line and float always shown. */
    private RodParts on(RodMaterial material, @Nullable String skin, @Nullable String reel, boolean full) {
        return new RodParts(material, skin, reel, full || line, full || bobber, hook, bait, lineColor, bobberColor, floatBody, bands,
                floatKind, lineStyle, lure, lureColor);
    }

    /** These parts with {@code spoon} clipped to the line's end (read anew each time: the lure is not in the cached tackle). */
    private RodParts withLure(ItemStack spoon) {
        String metal = SpoonItem.metalOf(spoon);
        return metal == null ? this : new RodParts(material, skin, reel, line, bobber, hook, bait, lineColor, bobberColor, floatBody,
                bands, floatKind, lineStyle, metal, color(spoon, 0xFFFFFF));
    }

    /** Whether a spoon is on: the float, the hook and the bait are not drawn. */
    public boolean spoon() {
        return lure != null;
    }

    /** A line's colour: its dye, else Tide's line's own, else (string, any other line that takes no dye) a pale monofilament. */
    public static int lineColorOf(ItemStack line) {
        return color(line, line.isEmpty() ? DyeRamps.UNDYED_LINE : TideTackle.lineColor(line.getItem(), DyeRamps.UNDYED_LINE));
    }

    /** A float's colour: Stardew Fishing's bobbers' (their dye or a colour of their own), else its dye, Tide's, Starcatcher's, the classic red. */
    private static int bobberColorOf(ItemStack bobber) {
        int plain = color(bobber, TideTackle.floatColor(bobber.getItem(), Starcatcher.floatColor(bobber, DyeRamps.AQUACULTURE_BOBBER)));
        return StardewFishing.floatColor(bobber, plain);
    }

    /** The colour of a dyeable tackle item (a line, a bobber, a spoon). */
    public static int color(ItemStack stack, int otherwise) {
        return !stack.isEmpty() && stack.getItem() instanceof DyeableLeatherItem dyeable ? dyeable.getColor(stack) & 0xFFFFFF : otherwise;
    }

    /** The colour of one of the composed model's tint indices ({@link RodTints}), as 0xRRGGBB. */
    public int tint(int index) {
        Ramp ramp = switch (index / 3) {
            case RodTints.LINE / 3 -> DyeRamps.of(lineColor);
            case RodTints.CAP / 3 -> DyeRamps.of(bobberColor);
            case RodTints.BODY / 3 -> DyeRamps.of(floatBody);
            case RodTints.BANDS / 3 -> DyeRamps.of(bands);
            default -> DyeRamps.of(0xFFFFFF);
        };
        return ramp.tone(index % 3);
    }
}
