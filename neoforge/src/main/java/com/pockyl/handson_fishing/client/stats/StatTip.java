package com.pockyl.handson_fishing.client.stats;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import com.pockyl.handson_fishing.rod.Stat;

import java.util.List;

/**
 * The stats in a tooltip, with their icons. A part's are rows ("+2 Drag", blue up, red down, as vanilla's attribute lines); a
 * rod's are chips, icon and number, five to a row (green over a plain rod, red under), so its whole sheet stays small.
 *
 * @param entries the stats shown: for a part its points, for a rod its values
 * @param chips   a rod's chips rather than a part's rows
 */
public record StatTip(List<Entry> entries, boolean chips) implements TooltipComponent {
    /** A stat shown; {@code tone} above 0 is good, below bad, 0 plain. */
    public record Entry(Stat stat, int value, int tone) {
    }

    /** Vanilla's attribute colours for a part's points. */
    static final int UP = 0xFF5555FF;
    static final int DOWN = 0xFFFF5555;
    /** A rod's chips: over a plain rod, under it, plain. */
    static final int GOOD = 0xFF7FD36A;
    static final int BAD = 0xFFE0645A;
    static final int PLAIN = 0xFFE9DDB8;

    private static final int ROW = 10;
    private static final int CHIP_ROW = 11;
    private static final int PER_ROW = 5;
    private static final int CHIP_GAP = 6;

    /** How it is drawn. */
    public static final class Client implements ClientTooltipComponent {
        private final StatTip tip;

        public Client(StatTip tip) {
            this.tip = tip;
        }

        @Override
        public int getHeight(Font font) {
            int count = tip.entries.size();
            return tip.chips ? (count + PER_ROW - 1) / PER_ROW * CHIP_ROW + 2 : count * ROW + 2;
        }

        @Override
        public int getWidth(Font font) {
            if (tip.chips) {
                return Math.min(PER_ROW, tip.entries.size()) * (chipWidth(font) + CHIP_GAP) - CHIP_GAP;
            }
            int width = 0;
            for (Entry entry : tip.entries) {
                width = Math.max(width, StatIcons.SIZE + 3 + font.width(rowText(entry)));
            }
            return width;
        }

        @Override
        public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor graphics) {
            for (int i = 0; i < tip.entries.size(); i++) {
                Entry entry = tip.entries.get(i);
                if (tip.chips) {
                    int cx = x + i % PER_ROW * (chipWidth(font) + CHIP_GAP);
                    int cy = y + 1 + i / PER_ROW * CHIP_ROW;
                    StatIcons.draw(graphics, entry.stat(), cx, cy);
                    int color = entry.tone() > 0 ? GOOD : entry.tone() < 0 ? BAD : PLAIN;
                    graphics.text(font, String.valueOf(entry.value()), cx + StatIcons.SIZE + 2, cy + 1, color);
                } else {
                    int ry = y + 1 + i * ROW;
                    StatIcons.draw(graphics, entry.stat(), x, ry);
                    graphics.text(font, rowText(entry), x + StatIcons.SIZE + 3, ry + 1, entry.value() > 0 ? UP : DOWN);
                }
            }
        }

        private static int chipWidth(Font font) {
            return StatIcons.SIZE + 2 + font.width("6");
        }

        private static Component rowText(Entry entry) {
            int points = entry.value();
            return points > 0
                    ? Component.translatable("attribute.modifier.plus.0", points, entry.stat().title())
                    : Component.translatable("attribute.modifier.take.0", -points, entry.stat().title());
        }
    }
}
