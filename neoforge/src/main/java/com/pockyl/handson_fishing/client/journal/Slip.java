package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.joml.Matrix4f;

import com.pockyl.diegesis.api.client.book.PageCanvas;
import com.pockyl.handson_fishing.client.rod.FishingRenderTypes;
import com.pockyl.handson_fishing.client.rod.RodBuffers;
import com.pockyl.handson_fishing.port.Clamp;

import java.util.ArrayList;
import java.util.List;

/**
 * What the mouse reads in a tooltip, for a hand (VR): there is no cursor to hang one at, so while the journal hangs in the air
 * ({@link VrJournal}) and a hand points at a thing on its pages, a slip of leather with the same words stands out over the book's top
 * edge, in the book's own plane. With the mouse it is never there.
 */
final class Slip {
    /** A page unit in the book's pixels, as the library's book has them. */
    private static final float UNIT = 0.06F;
    /** Units: the widest line of words, the margin round them, and how far the slip goes down behind the pages. */
    private static final float WIDEST = 118.0F;
    private static final float MARGIN = 4.0F;
    private static final float TUCKED = 8.0F;
    private static final float SCALE = 0.6F;
    private static final float LINE = 10.0F * SCALE;
    private static final int MOST_LINES = 12;
    /** How far it stands from the middle, over the page the hand is not at. */
    private static final float ASIDE = 34.0F;
    /** Seconds it takes to come up, and stays after the hand has left the thing: going from one tile to the next it does not wink. */
    private static final float COMES = 0.12F;
    private static final float STAYS = 0.15F;
    /** The leather, its edge and its seam: dark, so a tooltip's own colours read on it. */
    private static final int LEATHER = 0xFF2B1A10;
    private static final int EDGE = 0xFF6B4526;
    private static final int WORDS = 0xFFF2E6CC;

    /** What the page being drawn says of the thing pointed at; taken up by the next frame. */
    private static List<Component> said = List.of();
    private static boolean saidLeft;

    private List<Component> shown = List.of();
    private List<FormattedCharSequence> lines = List.of();
    private float since;
    private float up;
    private float aside;

    /** Lines about the rectangle of the page: at the cursor as ever, or on the slip. */
    static void tip(PageCanvas canvas, float x, float y, float width, float height, List<Component> about) {
        canvas.tooltip(x, y, width, height, about);
        if (canvas.hovered(x, y, width, height)) {
            say(canvas, about);
        }
    }

    /** An item's own tooltip for the rectangle of the page: at the cursor as ever, or on the slip. */
    static void tip(PageCanvas canvas, float x, float y, float width, float height, ItemStack stack) {
        canvas.tooltip(x, y, width, height, stack);
        if (canvas.hovered(x, y, width, height)) {
            say(canvas, stack.getTooltipLines(Item.TooltipContext.of(Minecraft.getInstance().level), Minecraft.getInstance().player,
                    TooltipFlag.NORMAL));
        }
    }

    private static void say(PageCanvas canvas, List<Component> about) {
        said = about;
        saidLeft = canvas.leftPage();
    }

    /** The journal opens: nothing is said yet. */
    void clear() {
        said = List.of();
        shown = List.of();
        lines = List.of();
        up = 0.0F;
    }

    /** Once a frame while the book hangs in the air. */
    void step(float deltaSeconds) {
        List<Component> now = said;
        said = List.of();
        if (!now.isEmpty()) {
            since = 0.0F;
            if (!now.equals(shown)) {
                shown = List.copyOf(now);
                lines = broken(shown);
                aside = saidLeft ? ASIDE : -ASIDE;
            }
        } else {
            since += deltaSeconds;
        }
        boolean stands = !lines.isEmpty() && since < STAYS;
        up = Clamp.clamp(up + (stands ? deltaSeconds : -deltaSeconds) / COMES, 0.0F, 1.0F);
        if (up <= 0.0F) {
            shown = List.of();
            lines = List.of();
        }
    }

    private static List<FormattedCharSequence> broken(List<Component> about) {
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> all = new ArrayList<>();
        about.forEach(line -> all.addAll(line.getString().isEmpty() ? List.of(FormattedCharSequence.EMPTY)
                : font.split(line, (int) (WIDEST / SCALE))));
        return all.size() > MOST_LINES ? List.copyOf(all.subList(0, MOST_LINES)) : List.copyOf(all);
    }

    /** Draws it from the middle of the book's head, in the book's pixels. */
    void paint(PoseStack pose, RodBuffers buffers, int light) {
        if (lines.isEmpty()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        float wide = 0.0F;
        for (FormattedCharSequence line : lines) {
            wide = Math.max(wide, font.width(line) * SCALE);
        }
        wide += 2.0F * MARGIN;
        float high = lines.size() * LINE + 2.0F * MARGIN - 1.0F;
        // Units run right and down as on the page; it starts at the book's top edge, the slip comes up from behind it.
        pose.pushPose();
        pose.last().pose().mul(new Matrix4f(-UNIT, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -UNIT, 0.0F, 0.0F, UNIT, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F));
        pose.translate(aside - wide / 2.0F, -high * Ink.ease(up), 0.0F);
        int lit = LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(light), AnglerJournal.STYLE.leastLight()),
                Math.max(LightCoordsUtil.sky(light), AnglerJournal.STYLE.leastLight()));
        Matrix4f matrix = pose.last().pose();
        VertexConsumer leather = buffers.getBuffer(FishingRenderTypes.plate());
        quad(leather, matrix, 0.0F, 0.0F, wide, high + TUCKED, 0.0F, EDGE, lit);
        quad(leather, matrix, 1.0F, 1.0F, wide - 1.0F, high + TUCKED, 0.15F, LEATHER, lit);
        for (int i = 0; i < lines.size(); i++) {
            pose.pushPose();
            pose.translate(MARGIN, MARGIN + i * LINE, 0.4F);
            pose.scale(SCALE, SCALE, 1.0F);
            buffers.submits().submitText(pose, 0.0F, 0.0F, lines.get(i), false, Font.DisplayMode.NORMAL, lit, WORDS, 0, 0);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void quad(VertexConsumer consumer, Matrix4f matrix, float x0, float y0, float x1, float y1, float lift, int argb, int light) {
        int a = argb >>> 24;
        int r = argb >> 16 & 0xFF;
        int g = argb >> 8 & 0xFF;
        int b = argb & 0xFF;
        consumer.addVertex(matrix, x0, y0, lift).setUv(0.5F, 0.5F).setColor(r, g, b, a).setLight(light);
        consumer.addVertex(matrix, x0, y1, lift).setUv(0.5F, 0.5F).setColor(r, g, b, a).setLight(light);
        consumer.addVertex(matrix, x1, y1, lift).setUv(0.5F, 0.5F).setColor(r, g, b, a).setLight(light);
        consumer.addVertex(matrix, x1, y0, lift).setUv(0.5F, 0.5F).setColor(r, g, b, a).setLight(light);
    }
}
