package com.pockyl.handson_fishing.rod;

import com.teammetallurgy.aquaculture.api.AquacultureAPI;
import com.teammetallurgy.aquaculture.api.bait.IBaitItem;
import com.teammetallurgy.aquaculture.item.AquaFishingRodItem;
import com.teammetallurgy.aquaculture.item.HookItem;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.tackle.CatchRoll;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A rod's stats: the blank's, plus what every part on it gives ({@link TackleTable}), and what each point does in the bite and
 * the fight. The same numbers the tooltips show are the ones the fishing uses.
 */
public final class TackleStats {
    /** The most luck or trophy points a rod can have. */
    public static final int MAX_BONUS = 3;

    /**
     * The pieces stats are read from: the blank's material, the reel's kind (null: none), Aquaculture's four slots and the lure
     * (empty: none; with one, the hook, the float and the bait are not counted).
     */
    public record Rig(RodMaterial material, @Nullable String reel, ItemStack line, ItemStack hook, ItemStack bobber, ItemStack bait,
                      ItemStack lure) {
        public Rig(RodMaterial material, @Nullable String reel, ItemStack line, ItemStack hook, ItemStack bobber, ItemStack bait) {
            this(material, reel, line, hook, bobber, bait, ItemStack.EMPTY);
        }

        Rig withLure(ItemStack lure) {
            return new Rig(material, reel, line, hook, bobber, bait, lure);
        }
    }

    private final Map<Stat, Integer> values;
    private final boolean reel;
    private final List<String> features;

    private TackleStats(Map<Stat, Integer> values, boolean reel, List<String> features) {
        this.values = values;
        this.reel = reel;
        this.features = features;
    }

    /** The stats of any rod: ours by what was put on it; a retired rod (Aquaculture's, vanilla's) as a wooden-reeled one. */
    public static TackleStats of(ItemStack rod) {
        return of(rig(rod));
    }

    /** What a rod's stats are read from. */
    public static Rig rig(ItemStack rod) {
        boolean ours = rod.getItem() instanceof RodItem;
        RodMaterial material = ours ? RodData.material(rod) : RodMaterial.of(rod.getItem());
        if (material == null) {
            material = RodMaterial.WOODEN;
        }
        String reel = ours ? RodData.reelKind(rod) : "wooden";
        if (!(rod.getItem() instanceof AquaFishingRodItem)) {
            return new Rig(material, reel, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        }
        return new Rig(material, reel, AquaFishingRodItem.getFishingLine(rod), hookOf(rod), AquaFishingRodItem.getBobber(rod),
                AquaFishingRodItem.getBait(rod), ours ? RodData.lure(rod) : ItemStack.EMPTY);
    }

    private static ItemStack hookOf(ItemStack rod) {
        var hook = AquaFishingRodItem.getHookType(rod);
        return hook == null || hook.getItem() == null ? ItemStack.EMPTY : new ItemStack(hook.getItem());
    }

    public static TackleStats of(Rig rig) {
        EnumMap<Stat, Integer> sum = new EnumMap<>(Stat.class);
        for (Stat stat : Stat.values()) {
            sum.put(stat, stat.rated() ? Stat.NEUTRAL : 0);
        }
        List<String> features = new ArrayList<>();
        // A spoon takes the line's end: the hook, the float and the bait wait unused in their slots.
        List<TackleTable.Part> parts = rig.lure().isEmpty()
                ? List.of(TackleTable.blank(rig.material()), TackleTable.reel(rig.reel()), TackleTable.line(rig.line()),
                        TackleTable.hook(rig.hook()), TackleTable.bobber(rig.bobber()), TackleTable.bait(rig.bait()))
                : List.of(TackleTable.blank(rig.material()), TackleTable.reel(rig.reel()), TackleTable.line(rig.line()),
                        TackleTable.spoon(rig.lure()));
        for (TackleTable.Part part : parts) {
            part.points().forEach((stat, points) -> sum.merge(stat, points, Integer::sum));
            part.features().stream().filter(feature -> !features.contains(feature)).forEach(features::add);
        }
        boolean reel = rig.reel() != null;
        for (Stat stat : Stat.values()) {
            int min = stat == Stat.STRENGTH ? 1 : 0;
            int max = stat.bonus() ? MAX_BONUS : Stat.MAX;
            sum.put(stat, Mth.clamp(sum.get(stat), min, max));
            if (stat.reelOnly() && !reel) {
                sum.put(stat, Stat.NEUTRAL);
            }
        }
        return new TackleStats(Collections.unmodifiableMap(sum), reel, List.copyOf(features));
    }

    /**
     * The rod's stats with {@code part} put on in place of what is there (a reel, a line, a float, a hook, a bait, a spoon), or with the
     * blank it installs; null when it is no part of a rod.
     */
    @Nullable
    public static TackleStats withPart(ItemStack rod, ItemStack part) {
        Rig rig = rig(rod);
        Rig changed = swapped(rig, rod, part);
        return changed == null ? null : of(changed);
    }

    @Nullable
    private static Rig swapped(Rig rig, ItemStack rod, ItemStack part) {
        if (part.isEmpty()) {
            return null;
        }
        if (part.getItem() instanceof SpoonItem) {
            return rod.getItem() instanceof RodItem ? rig.withLure(part) : null;
        }
        if (part.is(FishingItems.REELS)) {
            return new Rig(rig.material(), TackleTable.reelKind(part), rig.line(), rig.hook(), rig.bobber(), rig.bait(), rig.lure());
        }
        if (part.getItem() instanceof HookItem) {
            return new Rig(rig.material(), rig.reel(), rig.line(), part, rig.bobber(), rig.bait(), rig.lure());
        }
        if (part.getItem() instanceof IBaitItem) {
            return new Rig(rig.material(), rig.reel(), rig.line(), rig.hook(), rig.bobber(), part, rig.lure());
        }
        if (part.is(AquacultureAPI.Tags.FISHING_LINE)) {
            return new Rig(rig.material(), rig.reel(), part, rig.hook(), rig.bobber(), rig.bait(), rig.lure());
        }
        if (part.is(AquacultureAPI.Tags.BOBBER)) {
            return new Rig(rig.material(), rig.reel(), rig.line(), rig.hook(), part, rig.bait(), rig.lure());
        }
        RodMaterial material = BlankMaterials.installedBy(part);
        if (material != null && rod.getItem() instanceof RodItem && BlankMaterials.installs(rod, part.copyWithCount(BlankMaterials.COST))) {
            return new Rig(material, rig.reel(), rig.line(), rig.hook(), rig.bobber(), rig.bait(), rig.lure());
        }
        return null;
    }

    public int get(Stat stat) {
        return values.get(stat);
    }

    /** Points over a plain rod (rated stats) or the stat itself (strength, luck, trophy). */
    private int over(Stat stat) {
        return stat.rated() ? get(stat) - Stat.NEUTRAL : get(stat);
    }

    /** Whether the rod has a reel: without one it has no drag or retrieve of its own (a pole lifts the fish). */
    public boolean hasReel() {
        return reel;
    }

    /** What the parts do that no number says, as translation keys ({@link TackleTable#GLOWS}...). */
    public List<String> features() {
        return features;
    }

    // ---- What the points do ----

    public int strength() {
        return get(Stat.STRENGTH);
    }

    /** The strongest fish (by power, 1 to 6: a monster) the rod holds well: one above its strength. */
    public int holdsUpTo() {
        return Math.min(CatchRoll.MONSTER, strength() + 1);
    }

    /**
     * The chance a fish of {@code power} that came to the bait turns away from tackle too weak for it: none up to what the rod
     * holds, more than half one class above, nearly all beyond. Big fish come to strong rods; a monster to the strongest only.
     */
    public float tooStrong(int power) {
        int over = power - holdsUpTo();
        if (over <= 0) {
            return 0.0F;
        }
        return power >= CatchRoll.MONSTER ? 1.0F : over == 1 ? 0.6F : 0.9F;
    }

    /** How much longer a pull lasts before the drag slips: 15% a point. */
    public float drag() {
        return Math.max(0.55F, 1.0F + 0.15F * over(Stat.DRAG));
    }

    /** How fast the reel brings the line in against a plain one: 12% a point. */
    public double retrieve() {
        return 1.0D + 0.12D * over(Stat.RETRIEVE);
    }

    /** How fast the float leaves against a plain rod's cast: 8% a point. */
    public double cast() {
        return 1.0D + 0.08D * over(Stat.CAST);
    }

    /** Ticks the strike window is longer: 4 a point (one fewer below a plain rod). */
    public int strikeBonus() {
        return 4 * over(Stat.SENSITIVITY);
    }

    /** How far a nibble pulls the float down against a plain one: 25% a point. */
    public float nibbleDip() {
        return Math.max(0.5F, 1.0F + 0.25F * over(Stat.SENSITIVITY));
    }

    /** The chance a fish that looked the bait over turns away: a plain rod's one in ten, less by a third of that a point. */
    public float wary() {
        return Mth.clamp(0.1F - 0.035F * over(Stat.STEALTH), 0.0F, 0.35F);
    }

    /** How much faster the line eases while use is let go: 12% a point. */
    public float ease() {
        return 1.0F + 0.12F * over(Stat.COMFORT);
    }

    /** How much sooner (in tension) the reel bites again after a slip: 0.04 a point. */
    public float grip() {
        return 0.04F * over(Stat.COMFORT);
    }

    /** The wait for something to come against a plain rod's: 10% shorter a point. */
    public float bite() {
        return Mth.clamp(1.0F - 0.1F * over(Stat.BITE), 0.4F, 1.6F);
    }

    /** Luck added to the loot, as Luck of the Sea's. */
    public int luck() {
        return get(Stat.LUCK);
    }

    /** Leans a roll of 0..1 for a fish's weight toward the heavy end: more with every trophy point. */
    public double trophy(double roll) {
        int points = get(Stat.TROPHY);
        return points <= 0 ? roll : 1.0D - Math.pow(1.0D - roll, 1.0D + 0.6D * points);
    }
}
