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
import com.pockyl.handson_fishing.port.Clamp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the journal's pages are put together of: the words, fitted to their room once, and the small marks round them in pencil
 * ({@link Sketch}): dotted paths, keys and buttons to press, rules, bars, the places things lie in.
 */
final class Ink {
    /** Colours of words. Soft: labels. Water: what is here. Gold: what is done. */
    static final int SOFT = 0xFF7A5C3A;
    static final int WATER = 0xFF3C7A8A;
    static final int GOLD = 0xFFC08A1E;
    /** Where the ribbon hangs on a right page: headings at its height stay left of it. */
    static final float RIBBON_LEFT = 60.0F;
    /** Where the page arrows' corners begin: words that reach under them end above it. */
    static final float ARROWS_TOP = 79.0F;
    /** The smallest scale words are drawn at to stay whole; {@link #SMALLER} is the step down to it. */
    static final float LEAST = 0.36F;
    static final float SMALLER = 0.02F;
    /** A water's name too long for one line of its heading: two lines of this. */
    private static final float TWO_LINES = 0.45F;

    /** Between the dots of a path. */
    private static final float DOTS_APART = 2.2F;
    /** How far a place's second tone lies off its first, under the pointer. */
    private static final float TONE_OFF = 0.7F;
    private static final Sketch[] NUMBERS = {Sketch.NUMBER_1, Sketch.NUMBER_2, Sketch.NUMBER_3, Sketch.NUMBER_4};

    private Ink() {
    }

    /**
     * A dotted path from ({@code x0}, {@code y0}) to ({@code x1}, {@code y1}), bowed through the control point ({@code cx},
     * {@code cy}); {@code shown} 0 to 1 draws only that much of it from the start, so a path can be drawn on as a thing moves, then in
     * blue ({@code moving}).
     */
    static void path(PageCanvas canvas, float x0, float y0, float cx, float cy, float x1, float y1, float shown, boolean moving) {
        int dots = Math.max(2, (int) (length(x0, y0, cx, cy, x1, y1) / DOTS_APART));
        int last = Math.round(dots * Clamp.clamp(shown, 0.0F, 1.0F));
        for (int i = 0; i <= last; i++) {
            float t = (float) i / dots;
            Sketch dot = moving ? i % 2 == 0 ? Sketch.DROP_A : Sketch.DROP_B : i % 2 == 0 ? Sketch.DOT_A : Sketch.DOT_B;
            dot.draw(canvas, bezier(x0, cx, x1, t) - dot.wide / 2.0F, bezier(y0, cy, y1, t) - dot.high / 2.0F);
        }
    }

    /** A mouse, {@code 9 x 11}: the right button ({@code right}) or the left one coloured while pressed. */
    static void mouse(PageCanvas canvas, float x, float y, boolean right, boolean pressed) {
        if (pressed) {
            (right ? Sketch.MOUSE_RIGHT : Sketch.MOUSE_LEFT).draw(canvas, x, y);
        }
        Sketch.MOUSE.draw(canvas, x, y, Sketch.MOUSE.wide, 2);
    }

    /** A controller's round button, 9 x 9, coloured while pressed. */
    static void button(PageCanvas canvas, float x, float y, boolean pressed) {
        if (pressed) {
            Sketch.BUTTON_PRESSED.draw(canvas, x, y);
        }
        Sketch.BUTTON.draw(canvas, x, y, Sketch.BUTTON.wide, 2);
    }

    /** A key cap with its name, 8 high, no wider than {@code room} (a long name is written smaller): returns its width. */
    static float key(PageCanvas canvas, Component name, float x, float y, float room) {
        float scale = Math.min(0.45F, (room - 5.0F) / Math.max(1.0F, canvas.measure(name, 1.0F)));
        float wide = canvas.measure(name, scale) + 5.0F;
        // The cap is drawn long: its left end, and its right one moved up to it.
        float half = wide / 2.0F;
        Sketch.KEY.cut(canvas, x, y, 0.0F, half, 1);
        Sketch.KEY.cut(canvas, x + wide - Sketch.KEY.wide, y, Sketch.KEY.wide - half, Sketch.KEY.wide, 1);
        canvas.text(name, x + 2.5F, y + 1.6F + (0.45F - scale) * 4.0F, scale);
        return wide;
    }

    /** A step's number in its ring, 9 x 9. */
    static void number(PageCanvas canvas, int number, float x, float y) {
        NUMBERS[number - 1].draw(canvas, x, y);
    }

    /** The place of a fish or a part, {@code size} square: a light tone and its corners, darker under the pointer. */
    static void place(PageCanvas canvas, float x, float y, float size, boolean under) {
        // Three of them in turn, by where it lies: neighbours are not the same drawing.
        int which = Math.floorMod(Math.round(x) * 7 + Math.round(y) * 3, 3);
        (which == 0 ? Sketch.TILE_A : which == 1 ? Sketch.TILE_B : Sketch.TILE_C).draw(canvas, x, y, size, 0);
        if (under) {
            (which == 0 ? Sketch.TILE_B : Sketch.TILE_A).draw(canvas, x, y, size, 0);
            (which == 2 ? Sketch.TILE_B : Sketch.TILE_C).draw(canvas, x, y, size, 0);
        }
    }

    /** A row that is a link: {@code row}'s tone and its line as far as {@code wide}, darker under the pointer. */
    static void row(PageCanvas canvas, Sketch row, float x, float y, float wide, boolean under) {
        row.cut(canvas, x, y, 0.0F, wide, 0);
        if (under) {
            row.cut(canvas, x + TONE_OFF, y, 0.0F, wide - TONE_OFF, 0);
            row.cut(canvas, x + TONE_OFF * 2.0F, y, 0.0F, wide - TONE_OFF * 2.0F, 0);
        }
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
        text.visitWithoutResult((style, part) -> {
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
        Sketch.RULE.cut(canvas, x, y, 0.0F, wide, 0);
    }

    /** A bar as wide as its drawing, filled to {@code share} in gold or in the water's blue. */
    static void bar(PageCanvas canvas, float x, float y, float share, boolean gold) {
        Sketch fill = gold ? Sketch.BAR_GOLD : Sketch.BAR_WATER;
        fill.cut(canvas, x, y, 0.0F, fill.wide * Clamp.clamp(share, 0.0F, 1.0F), 0);
        Sketch.BAR.draw(canvas, x, y);
    }

    /** Smooth in and out over 0 to 1. */
    static float ease(float t) {
        float clamped = Clamp.clamp(t, 0.0F, 1.0F);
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
