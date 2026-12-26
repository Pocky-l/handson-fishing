package com.pockyl.handson_fishing.client.journal;

import net.minecraft.resources.ResourceLocation;

import com.pockyl.diegesis.api.client.book.PageCanvas;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.FishGuide;

/**
 * The journal's drawings in pencil, all on one sheet of nine pixels a page unit, drawn smoothly ({@link SmoothSheet}) over the paper's own
 * big pixels. Each is known by the plate it was drawn on (page units); the sheet holds only the inked part of it.
 */
enum Sketch {
    // The table is written with the sheet.
    // <sheet>
    ROD(3, 3, 484, 406, 23, 34, 62F, 52F),
    ROD_REEL(490, 3, 484, 406, 23, 34, 62F, 52F),
    ROD_LINE(321, 412, 259, 241, 224, 69, 62F, 52F),
    ROD_FLOAT(602, 730, 95, 138, 433, 223, 62F, 52F),
    BLANK(374, 912, 117, 118, 10, 17, 16F, 16F),
    STICKS(770, 1160, 84, 92, 7, 9, 12F, 12F),
    RIGGED(494, 912, 128, 112, 4, 20, 16F, 16F),
    BENT(268, 1353, 92, 81, 9, 22, 12F, 12F),
    REEL(3, 1160, 92, 98, 9, 5, 12F, 12F),
    STRING(90, 1353, 83, 84, 14, 15, 12F, 12F),
    FLOAT(548, 1050, 68, 102, 20, 4, 12F, 12F),
    QUILL(197, 1160, 73, 97, 16, 5, 12F, 12F),
    BRAID(563, 1160, 87, 93, 15, 7, 12F, 12F),
    BAIT(880, 1050, 62, 99, 24, 3, 12F, 12F),
    VOID_HOOK(722, 1050, 86, 100, 10, 2, 12F, 12F),
    FISH(582, 1516, 90, 56, 5, 13, 11F, 11F),
    WEIGHT(653, 1160, 38, 93, 26, 2, 10F, 11F),
    GIANT(900, 1261, 90, 86, 2, 4, 11F, 11F),
    LEVEL(811, 1050, 66, 100, 21, 3, 12F, 12F),
    JOURNAL(946, 1160, 70, 91, 12, 6, 11F, 11F),
    WATER_ANY(694, 1160, 73, 93, 17, 3, 12F, 12F),
    WATER_FRESH(857, 1160, 86, 92, 12, 6, 12F, 12F),
    WATER_COLD_SEA(3, 1353, 84, 86, 11, 8, 12F, 12F),
    WATER_COOL_SEA(3, 1261, 87, 89, 10, 13, 12F, 12F),
    WATER_SEA(718, 1261, 95, 88, 5, 9, 12F, 12F),
    WATER_DRY(98, 1160, 96, 98, 6, 4, 12F, 12F),
    WATER_JUNGLE(372, 1160, 91, 94, 7, 3, 12F, 12F),
    WATER_SWAMP(176, 1353, 89, 83, 10, 19, 12F, 12F),
    WATER_MUSHROOM(816, 1261, 81, 88, 13, 11, 12F, 12F),
    WATER_UNDERGROUND(619, 1050, 100, 101, 4, 6, 12F, 12F),
    WATER_LAVA(273, 1160, 96, 97, 5, 6, 12F, 12F),
    WATER_VOID(466, 1160, 94, 94, 7, 4, 12F, 12F),
    GRID_LARGE(583, 412, 241, 239, 0, 2, 27F, 27F),
    GRID_SMALL(827, 412, 185, 186, 2, 2, 21F, 21F),
    ARROW_DOWN_RIGHT(83, 730, 82, 177, 8, 7, 12F, 24F),
    ARROW_DOWN_LEFT(3, 730, 77, 179, 19, 6, 12F, 24F),
    ARROW_ON(578, 1655, 89, 17, 7, 13, 12F, 5F),
    ARROW_HOP(675, 1516, 60, 44, 4, 6, 8F, 7F),
    BACK(610, 1353, 97, 73, 6, 14, 12F, 11F),
    BACK_LIT(710, 1353, 96, 73, 7, 14, 12F, 11F),
    ON(809, 1353, 96, 73, 5, 14, 12F, 11F),
    ON_LIT(908, 1353, 96, 72, 5, 14, 12F, 11F),
    MOUSE(93, 1261, 73, 89, 4, 3, 9F, 11F),
    MOUSE_LEFT(787, 1516, 35, 42, 5, 4, 9F, 11F),
    MOUSE_RIGHT(825, 1516, 34, 42, 40, 4, 9F, 11F),
    BUTTON(452, 1353, 75, 75, 3, 3, 9F, 9F),
    BUTTON_PRESSED(738, 1516, 46, 43, 17, 18, 9F, 9F),
    KEY(77, 1442, 535, 69, 2, 2, 60F, 8.5F),
    PLUS(862, 1516, 41, 41, 2, 2, 5F, 5F),
    NUMBER_1(530, 1353, 77, 75, 2, 4, 9F, 9F),
    NUMBER_2(3, 1442, 71, 71, 5, 4, 9F, 9F),
    NUMBER_3(473, 1516, 67, 66, 9, 6, 9F, 9F),
    NUMBER_4(615, 1442, 70, 69, 7, 6, 9F, 9F),
    DOT_A(704, 1655, 9, 8, 5, 5, 2F, 2F),
    DOT_B(681, 1655, 6, 10, 6, 4, 2F, 2F),
    DROP_A(690, 1655, 11, 10, 4, 4, 2F, 2F),
    DROP_B(670, 1655, 8, 12, 5, 3, 2F, 2F),
    RULE(3, 1688, 522, 7, 4, 2, 60F, 1.4F),
    BAR(3, 1587, 527, 32, 2, 2, 59F, 4F),
    BAR_WATER(3, 1622, 524, 30, 3, 3, 59F, 4F),
    BAR_GOLD(3, 1655, 523, 30, 3, 3, 59F, 4F),
    TILE_A(458, 730, 141, 141, 1, 2, 16F, 16F),
    TILE_B(313, 730, 142, 142, 1, 1, 16F, 16F),
    TILE_C(168, 730, 142, 143, 1, 0, 16F, 16F),
    ROW(169, 1261, 546, 89, 2, 0, 61F, 10F),
    ROW_DOOR(3, 1050, 542, 107, 3, 0, 61F, 12F),
    STAR(553, 1655, 22, 21, 1, 1, 2.7F, 2.8F),
    HERE(529, 1655, 21, 25, 3, 2, 3F, 3.2F),
    TICK(906, 1516, 42, 37, 1, 3, 5.5F, 4.5F),
    QUESTION(543, 1516, 36, 62, 3, 1, 4.5F, 7.2F),
    POND(3, 1516, 467, 68, 9, 14, 54F, 10F),
    STAIN(3, 912, 368, 135, 14, 5, 44F, 16F),
    TONE(3, 412, 315, 315, 0, 0, 35F, 35F),
    WATERS(363, 1353, 86, 80, 6, 10, 11F, 11F);
    // </sheet>

    static final ResourceLocation PICTURE = HandsOnFishing.id("textures/entity/journal_drawings.png");
    static final int SHEET_WIDE = 1024;
    static final int SHEET_HIGH = 1712;
    /** Pixels of the sheet to a page unit. */
    static final float DENSITY = 9.0F;
    private static final int PLAIN = 0xFFFFFFFF;

    /** The inked part on the sheet, and where on the plate it begins; pixels. */
    final int u;
    final int v;
    final int inkWide;
    final int inkHigh;
    private final int left;
    private final int top;
    /** The plate, page units. */
    final float wide;
    final float high;

    Sketch(int u, int v, int inkWide, int inkHigh, int left, int top, float wide, float high) {
        this.u = u;
        this.v = v;
        this.inkWide = inkWide;
        this.inkHigh = inkHigh;
        this.left = left;
        this.top = top;
        this.wide = wide;
        this.high = high;
    }

    /** At its own size, the plate's corner at ({@code x}, {@code y}). */
    void draw(PageCanvas canvas, float x, float y) {
        draw(canvas, x, y, wide, 1);
    }

    /** The picture of a water, for its row, its pages and its fish. */
    static Sketch of(FishGuide.Habitat water) {
        return switch (water) {
            case ANY -> WATER_ANY;
            case FRESH -> WATER_FRESH;
            case COLD_SEA -> WATER_COLD_SEA;
            case COOL_SEA -> WATER_COOL_SEA;
            case SEA -> WATER_SEA;
            case DRY -> WATER_DRY;
            case JUNGLE -> WATER_JUNGLE;
            case SWAMP -> WATER_SWAMP;
            case MUSHROOM -> WATER_MUSHROOM;
            case UNDERGROUND -> WATER_UNDERGROUND;
            case LAVA -> WATER_LAVA;
            case VOID -> WATER_VOID;
        };
    }

    /** With its plate {@code across} units wide, on {@code layer} 0 to 3. */
    void draw(PageCanvas canvas, float x, float y, float across, int layer) {
        part(canvas, x, y, across / wide, 0.0F, wide, 1.0F, layer);
    }

    /** As {@link #draw}, {@code shown} 0 to 1 of its strength: it comes onto the page. */
    void fade(PageCanvas canvas, float x, float y, float shown, int layer) {
        part(canvas, x, y, 1.0F, 0.0F, wide, shown, layer);
    }

    /** Drawn in a square of {@code size}, as an icon: the plate's longer side fills it, the other is centred. */
    void icon(PageCanvas canvas, float x, float y, float size) {
        float scale = size / Math.max(wide, high);
        part(canvas, x + (size - wide * scale) / 2.0F, y + (size - high * scale) / 2.0F, scale, 0.0F, wide, 1.0F, 1);
    }

    /** Only the plate from {@code from} to {@code to} (its units across), where that part of it lies: a bar filled so far, a cap's end. */
    void cut(PageCanvas canvas, float x, float y, float from, float to, int layer) {
        part(canvas, x, y, 1.0F, from, to, 1.0F, layer);
    }

    private void part(PageCanvas canvas, float x, float y, float scale, float from, float to, float shown, int layer) {
        float first = Math.max(from * DENSITY - left, 0.0F);
        float last = Math.min(to * DENSITY - left, inkWide);
        int alpha = Math.round(shown * 255.0F);
        if (last <= first || alpha <= 0) {
            return;
        }
        float unit = scale / DENSITY;
        canvas.image(SmoothSheet.id(), SHEET_WIDE, SHEET_HIGH, u + first, v, last - first, inkHigh, x + (left + first) * unit,
                y + top * unit, (last - first) * unit, inkHigh * unit, alpha << 24 | PLAIN & 0xFFFFFF, layer);
    }
}
