package com.pockyl.handson_fishing.client.stats;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.diegesis.api.client.WorldHead;
import com.pockyl.handson_fishing.client.rod.FishingRenderTypes;
import com.pockyl.handson_fishing.client.rod.RodBuffers;
import com.pockyl.handson_fishing.client.stats.RodStatsPanel.Row;
import com.pockyl.handson_fishing.client.vr.HeldRod;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.TackleStats;

import java.util.List;

/**
 * The stats of a rod being built in a tracked hand (VR): a small card in the world over the reel, on the rod hand's side so that it hides
 * neither the parts nor the free hand, turned to the head. The same rows and colours as {@link RodStatsPanel}, with their names, as there
 * is no mouse to open it; a part in the fist at the rod shows what it would change.
 */
public final class StatsCard {
    /** Metres of a pixel of the card: a capital letter (seven of them) is a degree high from 0.8 m, as far as the reel is from the eyes. */
    private static final float PIXEL = 0.002F;
    /** Metres over the reel, and to the rod hand's side of it. */
    private static final double OVER = 0.22D;
    private static final double ASIDE = 0.2D;
    /** Seconds the card takes to follow the hand (a hand trembles, letters must not), and to open. */
    private static final double FOLLOWS = 0.12D;
    private static final float OPENS = 0.2F;
    /** Metres it may be left behind by a hand that moves fast. */
    private static final double LEFT_BEHIND = 0.15D;
    private static final float PULSE = 1.2F;

    private static final int PAD = 5;
    private static final int ROW = 11;
    private static final int SEGMENT = 5;
    private static final int SEGMENT_H = 4;
    private static final int GAP = 1;
    private static final int BODY = 0xD01A1512;
    private static final int BORDER = 0x905A4836;
    /** Pixels between the layers of the card, toward the eyes. */
    private static final float LAYER = 0.15F;

    /** The card's middle from the player's feet, eased. */
    @Nullable
    private Vec3 middle;
    private float open;
    private List<Row> rows = List.of();

    /**
     * Once a frame.
     *
     * @param part what the fist would put on, empty for nothing
     */
    public void frame(HeldRod rod, ItemStack stack, ItemStack part, float dt) {
        WorldHead head = WorldHands.head().orElse(null);
        var player = Minecraft.getInstance().player;
        if (head == null || player == null) {
            return;
        }
        TackleStats stats = TackleStats.of(stack);
        TackleStats then = part.isEmpty() ? null : TackleStats.withPart(stack, part);
        rows = RodStatsPanel.rows(stats, then == null ? stats : then);
        open = Math.min(1.0F, open + dt / OPENS);
        double scale = WorldHands.scale();
        Vec3 reel = rod.world(new Vector3f(RodGrip.AXIS, RodGrip.AXLE_Y, RodGrip.AXLE_Z));
        Vec3 right = head.forward().cross(new Vec3(0.0D, 1.0D, 0.0D));
        right = right.lengthSqr() < 1.0E-4D ? Vec3.ZERO : right.normalize();
        Vec3 feet = player.getPosition(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
        Vec3 want = reel.add(right.scale((rod.left() ? -ASIDE : ASIDE) * scale)).add(0.0D, OVER * scale, 0.0D).subtract(feet);
        middle = middle == null ? want : middle.lerp(want, 1.0D - Math.exp(-dt / FOLLOWS));
        Vec3 behind = middle.subtract(want);
        if (behind.length() > LEFT_BEHIND * scale) {
            middle = want.add(behind.normalize().scale(LEFT_BEHIND * scale));
        }
    }

    /** Draws it; the pose in the world's axes, in blocks from the rod hand's palm. */
    public void draw(PoseStack pose, RodBuffers buffers, HeldRod rod) {
        Minecraft minecraft = Minecraft.getInstance();
        WorldHead head = WorldHands.head().orElse(null);
        if (middle == null || head == null || minecraft.player == null || rows.isEmpty()) {
            return;
        }
        Vec3 at = middle.add(minecraft.player.getPosition(minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true)));
        Vector3f front = head.position().subtract(at).toVector3f().normalize();
        Vector3f right = head.up().toVector3f().cross(front);
        // Upright by the world, unless it is looked at from right above.
        Vector3f level = new Vector3f(0.0F, 1.0F, 0.0F).cross(front);
        right = level.length() > 0.3F ? level.normalize() : right.normalize();
        Vector3f up = new Vector3f(front).cross(right);

        Font font = minecraft.font;
        int names = 0;
        for (Row row : rows) {
            names = Math.max(names, font.width(row.stat().title()));
        }
        int bar = 0;
        for (Row row : rows) {
            bar = Math.max(bar, row.max() * (SEGMENT + GAP) - GAP);
        }
        int width = PAD + StatIcons.SIZE + 4 + names + 6 + bar + PAD;
        int height = PAD + rows.size() * ROW - 2 + PAD;
        float eased = 1.0F - (1.0F - open) * (1.0F - open) * (1.0F - open);
        float pixel = PIXEL * WorldHands.scale() * eased;

        pose.pushPose();
        pose.translate(at.x - rod.palm().x, at.y - rod.palm().y, at.z - rod.palm().z);
        pose.rotate(new Quaternionf().setFromNormalized(new Matrix3f(right, up, front)));
        pose.scale(pixel, -pixel, pixel);
        pose.translate(-width / 2.0F, -height / 2.0F, 0.0F);
        Matrix4f place = pose.last().pose();
        VertexConsumer card = buffers.getBuffer(FishingRenderTypes.plate());
        fill(card, place, 1, 1, width - 1, height - 1, 0.0F, BODY);
        fill(card, place, 2, 0, width - 2, 1, 0.0F, BORDER);
        fill(card, place, 2, height - 1, width - 2, height, 0.0F, BORDER);
        fill(card, place, 0, 2, 1, height - 2, 0.0F, BORDER);
        fill(card, place, width - 1, 2, width, height - 2, 0.0F, BORDER);
        float pulse = 0.55F + 0.45F * Mth.sin((System.currentTimeMillis() % 100000L) / 1000.0F * Mth.TWO_PI / PULSE);
        int y = PAD;
        for (Row row : rows) {
            int x = width - PAD - bar;
            for (int i = 0; i < row.max(); i++) {
                int from = x + i * (SEGMENT + GAP);
                fill(card, place, from, y + 2, from + SEGMENT, y + 2 + SEGMENT_H, LAYER, RodStatsPanel.segment(row, i, pulse));
                if (i < Math.max(row.now(), row.then())) {
                    fill(card, place, from, y + 2, from + SEGMENT, y + 3, 2.0F * LAYER, RodStatsPanel.GLINT);
                }
            }
            y += ROW;
        }
        y = PAD;
        for (Row row : rows) {
            icon(buffers.getBuffer(RenderTypes.text(StatIcons.SHEET)), place, row.stat(), PAD, y, LAYER);
            y += ROW;
        }
        pose.translate(0.0F, 0.0F, LAYER);
        y = PAD;
        for (Row row : rows) {
            Component name = row.stat().title();
            buffers.submits().submitText(pose, PAD + StatIcons.SIZE + 4, y + 1, name.getVisualOrderText(), false, Font.DisplayMode.NORMAL,
                    LightCoordsUtil.FULL_BRIGHT, RodStatsPanel.changed(row), 0, 0);
            y += ROW;
        }
        pose.popPose();
    }

    private static void fill(VertexConsumer out, Matrix4f place, float x0, float y0, float x1, float y1, float z, int colour) {
        int alpha = colour >>> 24;
        int red = colour >> 16 & 0xFF;
        int green = colour >> 8 & 0xFF;
        int blue = colour & 0xFF;
        out.addVertex(place, x0, y0, z).setUv(0.5F, 0.5F).setColor(red, green, blue, alpha).setLight(LightCoordsUtil.FULL_BRIGHT);
        out.addVertex(place, x0, y1, z).setUv(0.5F, 0.5F).setColor(red, green, blue, alpha).setLight(LightCoordsUtil.FULL_BRIGHT);
        out.addVertex(place, x1, y1, z).setUv(0.5F, 0.5F).setColor(red, green, blue, alpha).setLight(LightCoordsUtil.FULL_BRIGHT);
        out.addVertex(place, x1, y0, z).setUv(0.5F, 0.5F).setColor(red, green, blue, alpha).setLight(LightCoordsUtil.FULL_BRIGHT);
    }

    private static void icon(VertexConsumer out, Matrix4f place, Stat stat, float x, float y, float z) {
        float to = StatIcons.SIZE;
        float u0 = (float) StatIcons.u(stat) / StatIcons.SHEET_WIDTH;
        float u1 = u0 + to / StatIcons.SHEET_WIDTH;
        float v0 = (float) StatIcons.v(stat) / StatIcons.SHEET_HEIGHT;
        float v1 = v0 + to / StatIcons.SHEET_HEIGHT;
        out.addVertex(place, x, y, z).setColor(-1).setUv(u0, v0).setLight(LightCoordsUtil.FULL_BRIGHT);
        out.addVertex(place, x, y + to, z).setColor(-1).setUv(u0, v1).setLight(LightCoordsUtil.FULL_BRIGHT);
        out.addVertex(place, x + to, y + to, z).setColor(-1).setUv(u1, v1).setLight(LightCoordsUtil.FULL_BRIGHT);
        out.addVertex(place, x + to, y, z).setColor(-1).setUv(u1, v0).setLight(LightCoordsUtil.FULL_BRIGHT);
    }
}
