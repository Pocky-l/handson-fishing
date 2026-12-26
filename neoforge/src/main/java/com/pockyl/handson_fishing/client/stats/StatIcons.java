package com.pockyl.handson_fishing.client.stats;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.rod.Stat;

/** Each stat's icon, 9x9 pixels, all on one sheet in the order of {@link Stat}: five to a row, a clear pixel round each. */
public final class StatIcons {
    public static final int SIZE = 9;
    static final Identifier SHEET = HandsOnFishing.id("textures/gui/stat_icons.png");
    static final int SHEET_WIDTH = 64;
    static final int SHEET_HEIGHT = 32;
    private static final int PITCH = 10;
    private static final int ACROSS = 5;

    private StatIcons() {
    }

    public static void draw(GuiGraphicsExtractor graphics, Stat stat, int x, int y) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, SHEET, x, y, u(stat), v(stat), SIZE, SIZE, SHEET_WIDTH, SHEET_HEIGHT);
    }

    static int u(Stat stat) {
        return 1 + PITCH * (stat.ordinal() % ACROSS);
    }

    static int v(Stat stat) {
        return 1 + PITCH * (stat.ordinal() / ACROSS);
    }
}
