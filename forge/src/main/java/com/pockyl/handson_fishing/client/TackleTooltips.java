package com.pockyl.handson_fishing.client;

import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.station.RodBehavior;
import com.pockyl.handson_fishing.client.stats.RodStatsPanel;
import com.pockyl.handson_fishing.client.stats.StatTip;
import com.pockyl.handson_fishing.client.vr.HandWords;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.BlankMaterials;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.RodSkins;
import com.pockyl.handson_fishing.rod.SpoonItem;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.ArrayList;
import java.util.List;

/**
 * The stats in the tooltips, under the item's name: a part's points as icon rows ({@link StatTip}) and what it does besides; a
 * rod's whole sheet as icon chips and what it holds. While a rod is built, a part's tooltip also tells the side panel to show
 * what the part would change ({@link RodStatsPanel}).
 */
public final class TackleTooltips {
    private TackleTooltips() {
    }

    public static void registerFactories(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(StatTip.class, StatTip.Client::new);
    }

    /** The text lines: a rod's "Holds..." and every feature, gray, after whatever the item says itself. */
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        if (stack.getItem() instanceof RodItem) {
            if (!RodData.hasLine(stack)) {
                // The one thing to know about a blank, right under its name; gone once a line is on.
                lines.add(Math.min(1, lines.size()), HandWords.of(Component.translatable("tooltip." + HandsOnFishing.MOD_ID + ".rod.fit",
                        HandsOnFishing.sneakKey())).copy()
                        .withStyle(ChatFormatting.YELLOW));
            }
            // What makes the blank stronger (players looked for it in EMI); the recipe viewers show how much.
            Component upgrade = upgrade(RodData.material(stack));
            if (upgrade != null) {
                lines.add(Math.min(RodData.hasLine(stack) ? 1 : 2, lines.size()), upgrade);
            }
            String skin = RodData.skin(stack);
            if (skin != null) {
                lines.add(Component.translatable("tooltip." + HandsOnFishing.MOD_ID + ".rod.skin",
                        Component.translatable("skin." + HandsOnFishing.MOD_ID + "." + skin)).withStyle(ChatFormatting.GRAY));
            }
            TackleStats stats = TackleStats.of(stack);
            lines.add(Component.translatable("tooltip." + HandsOnFishing.MOD_ID + ".holds." + stats.holdsUpTo()).withStyle(ChatFormatting.GRAY));
            features(stats.features(), lines);
            return;
        }
        features(TackleTable.of(stack).features(), lines);
        if (stack.getItem() instanceof SpoonItem) {
            features(List.of(TackleTable.NEEDS_REEL), lines);
        }
        if (RodSkins.of(stack) != null) {
            features(List.of(TackleTable.SKIN), lines);
        }
    }

    /**
     * "Stronger with iron, gold or diamonds": every material this blank takes, by the rules of the hands, whose blank recipe the
     * server has (neptunium only while Aquaculture's neptunium is on); null when none is left.
     */
    @Nullable
    @SuppressWarnings("removal")
    private static Component upgrade(RodMaterial current) {
        String prefix = "tooltip." + HandsOnFishing.MOD_ID + ".rod.";
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        List<Component> names = new ArrayList<>();
        for (RodMaterial material : RodMaterial.values()) {
            if (BlankMaterials.takes(current, material) && connection != null && connection.getRecipeManager()
                    .byKey(new ResourceLocation(HandsOnFishing.MOD_ID, material.modelName() + "_blank")).isPresent()) {
                names.add(Component.translatable(prefix + "material." + material.modelName()));
            }
        }
        if (names.isEmpty()) {
            return null;
        }
        Component list = names.get(names.size() - 1);
        if (names.size() > 1) {
            MutableComponent head = names.get(0).copy();
            for (int i = 1; i < names.size() - 1; i++) {
                head.append(", ").append(names.get(i));
            }
            list = Component.translatable(prefix + "or", head, list);
        }
        return Component.translatable(prefix + "upgrade", list).withStyle(ChatFormatting.GRAY);
    }

    /** The icons, right under the name. */
    public static void onGather(RenderTooltipEvent.GatherComponents event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) {
            return;
        }
        if (!RodBehavior.building().isEmpty() && !(stack.getItem() instanceof RodItem)) {
            RodStatsPanel.hovered(stack);
        }
        StatTip tip = tip(stack);
        if (tip != null && !tip.entries().isEmpty()) {
            var elements = event.getTooltipElements();
            elements.add(Math.min(1, elements.size()), Either.right(tip));
        }
    }

    private static StatTip tip(ItemStack stack) {
        List<StatTip.Entry> entries = new ArrayList<>();
        if (stack.getItem() instanceof RodItem) {
            TackleStats stats = TackleStats.of(stack);
            for (Stat stat : Stat.values()) {
                int value = stats.get(stat);
                if (stat.reelOnly() && !stats.hasReel() || stat.bonus() && value == 0) {
                    continue;
                }
                int plain = stat.bonus() ? 0 : Stat.NEUTRAL;
                entries.add(new StatTip.Entry(stat, value, Integer.compare(value, plain)));
            }
            return new StatTip(entries, true);
        }
        TackleTable.Part part = TackleTable.of(stack);
        // Pluses first, then minuses.
        for (int sign : new int[] {1, -1}) {
            for (Stat stat : Stat.values()) {
                int points = part.get(stat);
                if (Integer.signum(points) == sign) {
                    entries.add(new StatTip.Entry(stat, points, sign));
                }
            }
        }
        return entries.isEmpty() ? null : new StatTip(entries, false);
    }

    private static void features(List<String> features, List<Component> lines) {
        for (String feature : features) {
            lines.add(Component.literal("• ").append(Component.translatable(feature)).withStyle(ChatFormatting.GRAY));
        }
    }
}
