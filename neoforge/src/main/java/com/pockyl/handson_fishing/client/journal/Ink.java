package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;

import com.pockyl.diegesis.api.client.book.PageCanvas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The journal's drawings in ink: dots a paper pixel square, so every line sits on the paper's own grid as a pen sketch would.
 * Paths are dotted, arrows end in two short strokes, small pictures (a mouse, a key, a step's number) are pixel patterns.
 */
final class Ink {
    /** The pen: the book's ink. Soft: labels and faint marks. Water: what is pressed or moving. Gold: what is done. */
    static final int PEN = 0xFF4A3418;
    static final int SOFT = 0xFF7A5C3A;
    static final int FAINT = 0xFFB8A27E;
    static final int WATER = 0xFF3C7A8A;
    static final int GOLD = 0xFFC08A1E;
    static final int RULE = 0x505A3C18;
    static final int GROOVE = 0x3A5A3C18;
    static final int WELL = 0x285A3C18;
    /** Where the ribbon hangs on a right page: headings at its height stay left of it. */
    static final float RIBBON_LEFT = 60.0F;
    /** Where the page arrows' corners begin: words that reach under them end above it. */
    static final float ARROWS_TOP = 79.0F;
    /** The smallest scale words are drawn at to stay whole; {@link #SMALLER} is the step down to it. */
    static final float LEAST = 0.36F;
    static final float SMALLER = 0.02F;
    /** A water's name too long for one line of its heading: two lines of this. */
    private static final float TWO_LINES = 0.45F;

    /** A mouse seen from above: {@code l} and {@code r} are its buttons, coloured when pressed. */
    private static final String[] MOUSE = {
            "..#####..",
            ".#ll#rr#.",
            "#lll#rrr#",
            "#lll#rrr#",
            "#########",
            "#.......#",
            "#.......#",
            "#.......#",
            "#.......#",
            ".#.....#.",
            "..#####.."};
    /** The ring a step's number stands in. */
    private static final String[] RING = {
            "..#####..",
            ".#.....#.",
            "#.......#",
            "#.......#",
            "#.......#",
            "#.......#",
            "#.......#",
            ".#.....#.",
            "..#####.."};

    private Ink() {
    }

    /** One dot of ink, on the paper's grid. */
    static void dot(PageCanvas canvas, float x, float y, int colour) {
        canvas.rect(Math.round(x), Math.round(y), 1.0F, 1.0F, colour, 2);
    }

    /**
     * A dotted path from ({@code x0}, {@code y0}) to ({@code x1}, {@code y1}), bowed through the control point ({@code cx},
     * {@code cy}); {@code shown} 0 to 1 draws only that much of it from the start, so a path can be drawn on as a thing moves.
     */
    static void path(PageCanvas canvas, float x0, float y0, float cx, float cy, float x1, float y1, float shown, int colour) {
        int dots = Math.max(2, (int) (length(x0, y0, cx, cy, x1, y1) / 2.5F));
        int last = Math.round(dots * Mth.clamp(shown, 0.0F, 1.0F));
        for (int i = 0; i <= last; i++) {
            float t = (float) i / dots;
            dot(canvas, bezier(x0, cx, x1, t), bezier(y0, cy, y1, t), colour);
        }
    }

    /** A dotted path ending in an arrow's head at ({@code x1}, {@code y1}). */
    static void arrow(PageCanvas canvas, float x0, float y0, float cx, float cy, float x1, float y1, int colour) {
        path(canvas, x0, y0, cx, cy, x1, y1, 1.0F, colour);
        // The head follows the path's last direction: from the control point to the end.
        head(canvas, x1, y1, x1 - cx, y1 - cy, colour);
    }

    /** An arrow's head at the tip, pointing along ({@code dx}, {@code dy}): two strokes of three dots swept back. */
    static void head(PageCanvas canvas, float x, float y, float dx, float dy, int colour) {
        float length = Mth.sqrt(dx * dx + dy * dy);
        if (length <= 0.0F) {
            return;
        }
        float ux = dx / length;
        float uy = dy / length;
        for (int side = -1; side <= 1; side += 2) {
            float cos = Mth.cos(0.7F);
            float sin = Mth.sin(0.7F) * side;
            float bx = -(ux * cos - uy * sin);
            float by = -(ux * sin + uy * cos);
            for (int i = 0; i <= 3; i++) {
                dot(canvas, x + bx * i, y + by * i, colour);
            }
        }
    }

    /** A mouse, {@code 9 x 11}: the right button ({@code right}) or the left one pressed, in water. */
    static void mouse(PageCanvas canvas, float x, float y, boolean right, boolean pressed) {
        int lit = pressed ? WATER : 0;
        pattern(canvas, MOUSE, x, y, '#', PEN);
        pattern(canvas, MOUSE, x, y, right ? 'r' : 'l', lit);
    }

    /** A controller's round button, 9 x 9, coloured while pressed. */
    static void button(PageCanvas canvas, float x, float y, boolean pressed) {
        pattern(canvas, RING, x, y, '#', PEN);
        canvas.rect(x + 3.0F, y + 3.0F, 3.0F, 3.0F, pressed ? WATER : FAINT, 1);
    }

    /** A key cap with its name, 8 high, no wider than {@code room} (a long name is written smaller): returns its width. */
    static float key(PageCanvas canvas, Component name, float x, float y, float room) {
        float scale = Math.min(0.45F, (room - 5.0F) / Math.max(1.0F, canvas.measure(name, 1.0F)));
        float wide = canvas.measure(name, scale) + 5.0F;
        canvas.outline(x, y, wide, 8.0F, PEN, 1);
        canvas.rect(x + 1.0F, y + 6.0F, wide - 2.0F, 1.0F, FAINT, 1);
        canvas.text(name, x + 2.5F, y + 1.6F + (0.45F - scale) * 4.0F, scale);
        return wide;
    }

    /** A plus between two things to press together, 5 x 5. */
    static void plus(PageCanvas canvas, float x, float y) {
        canvas.rect(x + 2.0F, y, 1.0F, 5.0F, PEN, 1);
        canvas.rect(x, y + 2.0F, 5.0F, 1.0F, PEN, 1);
    }

    /** A step's number in its ring, 9 x 9. */
    static void number(PageCanvas canvas, int number, float x, float y) {
        pattern(canvas, RING, x, y, '#', SOFT);
        Component digit = Component.literal(String.valueOf(number));
        float scale = 0.6F;
        canvas.text(digit, x + (9.0F - canvas.measure(digit, scale)) / 2.0F + 0.3F, y + 1.9F, scale);
    }

    /**
     * A heading from {@code x}, made smaller when it would run past {@code right}: a left page's title after the corner's icon, a
     * right page's clear of the ribbon at its top right.
     */
    static void heading(PageCanvas canvas, Component text, float x, float right, float y, float scale) {
        float wide = canvas.measure(text, scale);
        float room = right - x;
        float drawn = wide > room ? scale * room / wide : scale;
        canvas.text(text, x, y + (scale - drawn) * 4.0F, drawn);
    }

    /** A right page's heading, left of the ribbon. */
    static void rightHeading(PageCanvas canvas, Component text, float y, float scale) {
        heading(canvas, text, canvas.left() + 3.0F, RIBBON_LEFT, y, scale);
    }

    /** A name heading a page's tiles: one line at {@code scale} when it fits before {@code right}, else two smaller ones. */
    static void title(PageCanvas canvas, Component text, float x, float right, float y, float scale) {
        if (canvas.measure(text, scale) <= right - x) {
            canvas.text(text, x, y, scale);
        } else {
            wrapped(canvas, text, x, y - 1.3F, right - x, TWO_LINES, 2);
        }
    }

    /**
     * As {@link PageCanvas#wrapped}, by whole words: written smaller when a word, or all of it, would not fit at {@code scale}. The lines
     * are kept ({@link #fit}), so a page breaks its words once and not every frame. Returns the height drawn.
     */
    static float wrapped(PageCanvas canvas, Component text, float x, float y, float width, float scale, int maxLines) {
        Fit fit = fit(text, width, scale, maxLines);
        float line = Minecraft.getInstance().font.lineHeight * fit.scale();
        for (int i = 0; i < fit.lines().size(); i++) {
            canvas.text(fit.lines().get(i), x, y + i * line, fit.scale());
        }
        return fit.lines().size() * line;
    }

    /** How high {@link #wrapped} writes {@code text}. */
    static float wrappedHeight(Component text, float width, float scale, int maxLines) {
        Fit fit = fit(text, width, scale, maxLines);
        return fit.lines().size() * Minecraft.getInstance().font.lineHeight * fit.scale();
    }

    /** A name in lines of whole words, each centred on {@code middle}. */
    static void centred(PageCanvas canvas, Component name, float middle, float y, float width, float scale, int maxLines) {
        Fit fit = fit(name, width, scale, maxLines);
        float high = Minecraft.getInstance().font.lineHeight * fit.scale();
        for (int i = 0; i < fit.lines().size(); i++) {
            Component line = fit.lines().get(i);
            canvas.text(line, middle - canvas.measure(line, fit.scale()) / 2.0F, y + i * high, fit.scale());
        }
    }

    // ---- Words fitted once ----

    /** Words to fit: what, how wide, the scale wanted, the most lines. */
    private record Words(Component text, float width, float scale, int maxLines) {
    }

    /** How they fit: the scale they are written at and their lines, the last cut short with an ellipsis when there were more. */
    private record Fit(float scale, List<Component> lines) {
    }

    /** What the fitted words were measured with: the language (a new one after every resource reload), the font, the window. */
    private record Measured(Language language, boolean unicode, int width, int height, double guiScale) {
        static Measured now() {
            Minecraft minecraft = Minecraft.getInstance();
            Window window = minecraft.getWindow();
            return new Measured(Language.getInstance(), minecraft.isEnforceUnicode(), window.getWidth(), window.getHeight(),
                    window.getGuiScale());
        }

        boolean same(Measured other) {
            return other != null && language == other.language && unicode == other.unicode && width == other.width && height == other.height
                    && guiScale == other.guiScale;
        }
    }

    /** More texts than the open pages can hold: texts that keep changing would pile up. */
    private static final int MOST_FITS = 512;
    private static final Map<Words, Fit> FITS = new HashMap<>();
    private static Measured measured;
    private static int round;

    /** Forgets every fitted text: the pages were built anew. */
    static void forget() {
        FITS.clear();
        round++;
    }

    /** Goes up whenever the fitted texts were forgotten; what else is worked out from them is old then. */
    static int round() {
        Measured now = Measured.now();
        if (!now.same(measured)) {
            measured = now;
            forget();
        }
        return round;
    }

    private static Fit fit(Component text, float width, float scale, int maxLines) {
        round();
        Words words = new Words(text, width, scale, maxLines);
        Fit fit = FITS.get(words);
        if (fit == null) {
            if (FITS.size() >= MOST_FITS) {
                FITS.clear();
            }
            fit = lines(text, width, fitted(text, width, scale, maxLines), maxLines);
            // The key keeps a copy: a component may still be added to by whoever made it.
            FITS.put(new Words(text.copy(), width, scale, maxLines), fit);
        }
        return fit;
    }

    private static Fit lines(Component text, float width, float scale, int maxLines) {
        Font font = Minecraft.getInstance().font;
        int room = Math.max(1, (int) (width / scale));
        List<FormattedText> all = font.getSplitter().splitLines(text, room, Style.EMPTY);
        List<Component> lines = new ArrayList<>();
        for (int i = 0; i < Math.min(all.size(), maxLines); i++) {
            boolean cut = i == maxLines - 1 && all.size() > maxLines;
            MutableComponent line = component(cut ? font.substrByWidth(all.get(i), room - font.width("…")) : all.get(i));
            lines.add(cut ? line.append("…") : line);
        }
        return new Fit(scale, List.copyOf(lines));
    }

    private static MutableComponent component(FormattedText text) {
        MutableComponent line = Component.empty();
        text.visit((style, part) -> {
            line.append(Component.literal(part).withStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return line;
    }

    /** The scale, {@code scale} or less, at which {@code text} takes {@code maxLines} lines at most and no word is broken. */
    private static float fitted(Component text, float width, float scale, int maxLines) {
        Font font = Minecraft.getInstance().font;
        int longest = 1;
        for (String word : text.getString().split("\\s+")) {
            longest = Math.max(longest, font.width(word));
        }
        for (float drawn = scale; drawn > LEAST; drawn -= SMALLER) {
            int room = (int) (width / drawn);
            if (longest <= room && font.getSplitter().splitLines(text, room, Style.EMPTY).size() <= maxLines) {
                return drawn;
            }
        }
        return Math.min(scale, LEAST);
    }

    /** A thin rule across a page, from {@code x} for {@code wide}. */
    static void rule(PageCanvas canvas, float x, float y, float wide) {
        canvas.rect(x, y, wide, 0.6F, RULE, 0);
    }

    /** A bar: its groove, its fill to {@code share} over it. */
    static void bar(PageCanvas canvas, float x, float y, float wide, float share, int fill) {
        canvas.rect(x, y, wide, 3.0F, GROOVE, 0);
        float filled = wide * Mth.clamp(share, 0.0F, 1.0F);
        if (filled > 0.0F) {
            canvas.rect(x, y, filled, 3.0F, fill, 1);
        }
    }

    /** The cells of {@code rows} marked {@code mark}, in {@code colour} (0 draws nothing), each run of a row as one rectangle. */
    static void pattern(PageCanvas canvas, String[] rows, float x, float y, char mark, int colour) {
        if (colour == 0) {
            return;
        }
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            int from = -1;
            for (int column = 0; column <= line.length(); column++) {
                boolean on = column < line.length() && line.charAt(column) == mark;
                if (on && from < 0) {
                    from = column;
                } else if (!on && from >= 0) {
                    canvas.rect(x + from, y + row, column - from, 1.0F, colour, 2);
                    from = -1;
                }
            }
        }
    }

    /** Smooth in and out over 0 to 1. */
    static float ease(float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        return clamped * clamped * (3.0F - 2.0F * clamped);
    }

    static float bezier(float a, float control, float b, float t) {
        float u = 1.0F - t;
        return u * u * a + 2.0F * u * t * control + t * t * b;
    }

    private static float length(float x0, float y0, float cx, float cy, float x1, float y1) {
        return Mth.sqrt((cx - x0) * (cx - x0) + (cy - y0) * (cy - y0)) + Mth.sqrt((x1 - cx) * (x1 - cx) + (y1 - cy) * (y1 - cy));
    }
}
