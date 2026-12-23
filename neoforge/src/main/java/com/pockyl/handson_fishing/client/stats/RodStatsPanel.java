package com.pockyl.handson_fishing.client.stats;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ScreenEvent;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.station.RodBehavior;
import com.pockyl.handson_fishing.port.Clamp;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleStats;

import java.util.ArrayList;
import java.util.List;

/**
 * The rod's stats at the right of the screen while it is built. At rest a slim strip: an icon and a bar of segments for each
 * stat, no words. A plain rod fills three segments; those over plain are gold, those it lacks under plain dark red. Under the
 * mouse the strip opens to the left: the rod and what it holds above, each stat's name and number beside its bar, what the
 * parts do below, and over a row what that stat does. The bars stay where they are while it opens.
 *
 * <p>A part on the cursor or under it shows on the bars what it would change: segments it adds pulse green, those it takes
 * pulse red (open, the numbers and "Holds" turn green or red too, and the part is named at the foot). Drawn over the scene,
 * under its tooltips.
 */
public final class RodStatsPanel {
    private static final int PAD = 5;
    private static final int ROW = 11;
    private static final int SEGMENT = 5;
    private static final int SEGMENT_H = 4;
    private static final int GAP = 1;
    private static final int MARGIN = 6;
    /** Seconds to slide in, and to open or close under the mouse. */
    private static final float SLIDE = 0.25F;
    private static final float OPEN = 0.16F;
    private static final float PULSE = 1.2F;
    /** Above the scene, below the tooltips (vanilla draws them 400 out). */
    private static final float Z = 200.0F;

    private static final int BODY = 0xB0161210;
    private static final int BODY_OPEN = 0xE01A1512;
    private static final int BORDER = 0x705A4836;
    private static final int RULE = 0x505A4836;
    private static final int NAME = 0xFFFFFFFF;
    private static final int LABEL = 0xFFC9BCA6;
    private static final int DIM = 0xFF9A8E7C;
    private static final int PLAIN = 0xFFE9DDB8;
    private static final int OVER = 0xFFF2C14E;
    private static final int UNDER = 0xFF6A2A25;
    private static final int EMPTY = 0xFF3A322A;
    private static final int GOOD = 0xFF7FD36A;
    private static final int BAD = 0xFFE0645A;
    private static final int PART = 0xFFFFE08A;
    /** A pixel of light along the top of a filled segment. */
    static final int GLINT = 0x40FFFFFF;

    private static ItemStack hovered = ItemStack.EMPTY;
    private static long hoveredAt;
    private static long openedAt = -1L;
    private static long lastFrame;
    /** How far the strip is opened, 0..1, and its rectangle last frame (the mouse over it keeps it open). */
    private static float open;
    private static int lastX0;
    private static int lastY0;
    private static int lastX1;
    private static int lastY1;

    private RodStatsPanel() {
    }

    /** A stack's tooltip was just gathered while the rod is built: the panel shows what it would change, this frame. */
    public static void hovered(ItemStack stack) {
        hovered = stack;
        hoveredAt = System.currentTimeMillis();
    }

    public static void onRender(ScreenEvent.Render.Post event) {
        ItemStack rod = RodBehavior.building();
        if (rod.isEmpty() || event.getScreen() != RodBehavior.screen()) {
            openedAt = -1L;
            open = 0.0F;
            return;
        }
        long now = System.currentTimeMillis();
        if (openedAt < 0L) {
            openedAt = now;
            lastFrame = now;
            lastX0 = lastY0 = lastX1 = lastY1 = 0;
        }
        float delta = Math.min(0.1F, (now - lastFrame) / 1000.0F);
        lastFrame = now;
        int mouseX = event.getGuiGraphics().mouseX();
        int mouseY = event.getGuiGraphics().mouseY();
        boolean over = mouseX >= lastX0 - 2 && mouseX < lastX1 + 2 && mouseY >= lastY0 - 2 && mouseY < lastY1 + 2;
        open = Clamp.clamp(open + (over ? delta : -delta) / OPEN, 0.0F, 1.0F);

        ItemStack part = preview();
        TackleStats stats = TackleStats.of(rod);
        TackleStats then = part.isEmpty() ? null : TackleStats.withPart(rod, part);
        // A part that changes nothing (the one already on, hovered on the rod) is no preview.
        if (then == null || same(stats, then)) {
            part = ItemStack.EMPTY;
            then = stats;
        }
        draw(event.getGuiGraphics(), rod, part, stats, then, mouseX, mouseY, now);
    }

    private static boolean same(TackleStats a, TackleStats b) {
        for (Stat stat : Stat.values()) {
            if (a.get(stat) != b.get(stat)) {
                return false;
            }
        }
        return a.hasReel() == b.hasReel() && a.features().equals(b.features());
    }

    /** The part on the cursor, else the one whose tooltip is shown now. */
    private static ItemStack preview() {
        Player player = Minecraft.getInstance().player;
        ItemStack carried = player == null ? ItemStack.EMPTY : player.containerMenu.getCarried();
        if (!carried.isEmpty()) {
            return carried;
        }
        return System.currentTimeMillis() - hoveredAt < 100L ? hovered : ItemStack.EMPTY;
    }

    record Row(Stat stat, int now, int then, int max) {
    }

    private static void draw(GuiGraphicsExtractor graphics, ItemStack rod, ItemStack part, TackleStats stats, TackleStats then, int mouseX, int mouseY,
                             long now) {
        Font font = Minecraft.getInstance().font;
        float e = ease(open);
        List<Row> rows = rows(stats, then);
        int labels = 0;
        for (Row row : rows) {
            labels = Math.max(labels, font.width(row.stat().title()));
        }
        int bar = Stat.MAX * (SEGMENT + GAP) - GAP;
        int number = font.width("6") + 4;
        int closedW = PAD + StatIcons.SIZE + 4 + bar + PAD;
        int openW = Math.max(PAD + StatIcons.SIZE + 4 + labels + 6 + bar + number + PAD, 124);
        int width = Math.round(Mth.lerp(e, closedW, openW));
        int inner = openW - 2 * PAD;

        // What appears around the bars once open: the head above, the features and the part below.
        Component holds = Component.translatable("tooltip." + HandsOnFishing.MOD_ID + ".holds." + then.holdsUpTo());
        List<FormattedCharSequence> holdsLines = font.split(holds, inner - 20);
        int headH = 6 + Math.max(18, 10 + 10 * holdsLines.size()) + 4;
        List<FormattedCharSequence> features = new ArrayList<>();
        for (String feature : then.features()) {
            features.addAll(font.split(Component.literal("• ").append(Component.translatable(feature)), inner));
        }
        int footH = (features.isEmpty() ? 0 : 3 + features.size() * 10) + (part.isEmpty() ? 0 : 5 + 18);

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        int rowsH = rows.size() * ROW - 2;
        float shown = Math.min(1.0F, (now - openedAt) / 1000.0F / SLIDE);
        int right = screenW - MARGIN + Math.round((1.0F - ease(shown)) * (closedW + MARGIN));
        int x = right - width;
        int rowsTop = (screenH - rowsH) / 2 - 8;
        int top = rowsTop - PAD - Math.round(e * headH);
        int bottom = rowsTop + rowsH + PAD + Math.round(e * footH);
        lastX0 = x;
        lastY0 = top;
        lastX1 = right;
        lastY1 = bottom;

        graphics.pose().pushMatrix();
        card(graphics, x, top, right, bottom, e);
        graphics.enableScissor(x + 1, top + 1, right - 1, bottom - 1);
        int textAlpha = Math.round(Clamp.clamp((e - 0.35F) / 0.65F, 0.0F, 1.0F) * 255.0F);
        boolean words = textAlpha >= 8;
        int left = x + PAD;

        if (words) {
            int headY = rowsTop - PAD - headH + 6;
            graphics.item(rod, left, headY);
            int textX = left + 20;
            graphics.text(font, font.plainSubstrByWidth(rod.getHoverName().getString(), inner - 20), textX, headY, alpha(NAME, textAlpha));
            boolean holdsChange = then.holdsUpTo() != stats.holdsUpTo();
            int holdsColor = !holdsChange ? DIM : then.holdsUpTo() > stats.holdsUpTo() ? GOOD : BAD;
            for (int i = 0; i < holdsLines.size(); i++) {
                graphics.text(font, holdsLines.get(i), textX, headY + 10 + 10 * i, alpha(holdsColor, textAlpha));
            }
            graphics.fill(left, rowsTop - PAD - 1, right - PAD, rowsTop - PAD, alpha(RULE, textAlpha));
        }

        float pulse = 0.55F + 0.45F * Mth.sin((now % 100000L) / 1000.0F * Mth.TWO_PI / PULSE);
        int barX = right - PAD - Math.round(e * number) - bar;
        int rowY = rowsTop;
        Row overRow = null;
        int overY = 0;
        if (words) {
            // The names, cut short of the bars while the strip opens.
            graphics.enableScissor(left, rowsTop - 1, barX - 3, rowsTop + rowsH + 1);
            int labelY = rowsTop;
            for (Row row : rows) {
                graphics.text(font, row.stat().title(), left + StatIcons.SIZE + 4, labelY + 1, alpha(LABEL, textAlpha));
                labelY += ROW;
            }
            graphics.disableScissor();
        }
        for (Row row : rows) {
            StatIcons.draw(graphics, row.stat(), left, rowY);
            if (words) {
                int color = row.then() == row.now() ? PLAIN : row.then() > row.now() ? GOOD : BAD;
                graphics.text(font, String.valueOf(row.then()), right - PAD - font.width(String.valueOf(row.then())), rowY + 1,
                        alpha(color, textAlpha));
            }
            segments(graphics, row, barX, rowY + 2, pulse);
            if (e > 0.9F && mouseX >= x && mouseX < right && mouseY >= rowY - 1 && mouseY < rowY - 1 + ROW) {
                overRow = row;
                overY = rowY;
            }
            rowY += ROW;
        }

        if (words) {
            int footY = rowsTop + rowsH + PAD;
            if (!features.isEmpty()) {
                footY += 1;
                for (FormattedCharSequence line : features) {
                    graphics.text(font, line, left, footY, alpha(DIM, textAlpha));
                    footY += 10;
                }
            }
            if (!part.isEmpty()) {
                footY += 1;
                graphics.fill(left, footY, right - PAD, footY + 1, alpha(RULE, textAlpha));
                footY += 4;
                graphics.item(part, left, footY);
                graphics.text(font, font.plainSubstrByWidth(part.getHoverName().getString(), inner - 20), left + 20, footY + 4,
                        alpha(PART, textAlpha));
            }
        }
        graphics.disableScissor();
        graphics.pose().popMatrix();

        if (overRow != null) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            lines.add(overRow.stat().title().getVisualOrderText());
            lines.addAll(font.split(Component.translatable(overRow.stat().key() + ".desc").withStyle(ChatFormatting.GRAY), 170));
            // Beside the panel at the row's height, never over the bars: the tooltip goes left of the point when it does not fit right.
            graphics.setTooltipForNextFrame(font, lines, x, overY + 10);
        }
    }

    /** The stats shown: drag and retrieve only with a reel (now or with the part), luck and trophy only when there are any. */
    static List<Row> rows(TackleStats now, TackleStats then) {
        List<Row> rows = new ArrayList<>();
        for (Stat stat : Stat.values()) {
            if (stat.reelOnly() && !now.hasReel() && !then.hasReel()) {
                continue;
            }
            int from = stat.reelOnly() && !now.hasReel() ? 0 : now.get(stat);
            int to = stat.reelOnly() && !then.hasReel() ? 0 : then.get(stat);
            if (stat.bonus() && from == 0 && to == 0) {
                continue;
            }
            rows.add(new Row(stat, from, to, stat.bonus() ? TackleStats.MAX_BONUS : Stat.MAX));
        }
        return rows;
    }

    /** One stat's bar: plain segments, gold over plain, dark red where it falls short of plain; the part's change pulsing. */
    private static void segments(GuiGraphicsExtractor graphics, Row row, int x, int y, float pulse) {
        for (int i = 0; i < row.max(); i++) {
            int segmentX = x + i * (SEGMENT + GAP);
            graphics.fill(segmentX, y, segmentX + SEGMENT, y + SEGMENT_H, segment(row, i, pulse));
            if (i < row.now() || i < row.then()) {
                graphics.fill(segmentX, y, segmentX + SEGMENT, y + 1, GLINT);
            }
        }
    }

    /** The colour of one segment of a stat's bar; {@code pulse}: the change's strength now. */
    static int segment(Row row, int i, float pulse) {
        int plain = row.stat().bonus() ? 0 : Stat.NEUTRAL;
        boolean had = i < row.now();
        boolean will = i < row.then();
        if (had && will) {
            return i < plain ? PLAIN : OVER;
        }
        if (will) {
            return alpha(GOOD, Math.round(255 * pulse));
        }
        if (had) {
            return alpha(BAD, Math.round(255 * pulse));
        }
        return i < plain ? UNDER : EMPTY;
    }

    /** The colour of a stat's name where no number tells what a part changes: green for more, red for less. */
    static int changed(Row row) {
        return row.then() == row.now() ? LABEL : row.then() > row.now() ? GOOD : BAD;
    }

    /** A soft card, its corners cut: see-through at rest, darker open. */
    private static void card(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, float e) {
        int body = lerpColor(BODY, BODY_OPEN, e);
        graphics.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, body);
        graphics.fill(x0 + 2, y0, x1 - 2, y0 + 1, BORDER);
        graphics.fill(x0 + 2, y1 - 1, x1 - 2, y1, BORDER);
        graphics.fill(x0, y0 + 2, x0 + 1, y1 - 2, BORDER);
        graphics.fill(x1 - 1, y0 + 2, x1, y1 - 2, BORDER);
        graphics.fill(x0 + 1, y0 + 1, x0 + 2, y0 + 2, BORDER);
        graphics.fill(x1 - 2, y0 + 1, x1 - 1, y0 + 2, BORDER);
        graphics.fill(x0 + 1, y1 - 2, x0 + 2, y1 - 1, BORDER);
        graphics.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, BORDER);
    }

    private static float ease(float t) {
        float u = 1.0F - t;
        return 1.0F - u * u * u;
    }

    private static int alpha(int color, int alpha) {
        int a = Clamp.clamp(alpha * ((color >>> 24) & 0xFF) / 255, 0, 255);
        return a << 24 | color & 0xFFFFFF;
    }

    private static int lerpColor(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = (a >>> shift) & 0xFF;
            int cb = (b >>> shift) & 0xFF;
            out |= Math.round(Mth.lerp(t, ca, cb)) << shift;
        }
        return out;
    }
}
