package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import java.util.function.Consumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import org.joml.Vector3fc;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.rod.RodParts;

/**
 * What code adds over a composed rod wherever it is drawn: the line along the rod from the reel (none without a reel: the line is
 * tied to the tip) and, while it is not cast, what hangs from the tip ({@link Hanging}: the line as a rope, the float, the hook
 * under it, the bait on the hook), and the reel's crank while it turns. In an inventory slot "down" is the screen's and nothing
 * swings. A rod without a line has none of it.
 */
public final class RodExtras {
    /** Who holds the item being drawn, if anyone: told by the item renderer around each held item. */
    @Nullable
    private static LivingEntity holder;
    /** How far the eye is put in front of an inventory slot: the view there is orthographic, every ray straight on. */
    private static final float GUI_EYE = 1000.0F;

    private RodExtras() {
    }

    public static void holder(@Nullable LivingEntity entity) {
        holder = entity;
    }

    @Nullable
    static LivingEntity holder() {
        return holder;
    }

    /** What the rod's item model hands over for one drawing of a rod: the stack, its parts, the composed rod and its holder. */
    record Args(ItemStack stack, RodParts parts, ComposedRod rod, @Nullable LivingEntity holder, boolean bends) {
    }

    /**
     * 1.21.11 line: the extras are a special model in the rod's item render state, drawn at its turn with the display transform
     * applied (the same space the 1.21.1 line's item renderer hook had); written into {@link SubmittedBuffers}, then submitted.
     */
    static final SpecialModelRenderer<Args> RENDERER = new SpecialModelRenderer<>() {
        @Override
        public void submit(@Nullable Args args, ItemDisplayContext context, PoseStack pose, SubmitNodeCollector collector, int light,
                int overlay, boolean foil, int outline) {
            if (args == null) {
                return;
            }
            SubmittedBuffers buffers = new SubmittedBuffers();
            LivingEntity was = holder;
            holder = args.holder();
            try {
                afterModel(args.stack(), context, pose, buffers, light, overlay, args.rod(), args.parts(), args.bends());
            } finally {
                holder = was;
            }
            buffers.submitTo(collector);
        }

        @Override
        public void getExtents(Consumer<Vector3fc> output) {
        }

        @Nullable
        @Override
        public Args extractArgument(ItemStack stack) {
            return null;
        }
    };

    /** With the pose in the model's space (its display transform applied). */
    static void afterModel(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
            ComposedRod rod, RodParts parts, boolean bends) {
        boolean gui = context == ItemDisplayContext.GUI;
        RodBend bend = null;
        if (bends) {
            pose.pushPose();
            pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
            bend = RodBend.of(holder, ViewSpace.toView(pose.last().pose(), gui).invert(),
                    Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
            if (bend != null) {
                bend.draw(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), rod.drawn(), stack, light, overlay);
            }
            pose.popPose();
        }
        if (!parts.line()) {
            // A reel just put on in the rod's scene turns its crank before any line is on.
            if (rod.crankApart()) {
                pose.pushPose();
                pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
                Hanging.crank(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), rod.crank,
                        CastMotion.crank(holder, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true)), light, overlay);
                pose.popPose();
            }
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        pose.pushPose();
        // From here on, in the rod's model pixels.
        pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        // The pose's own space turned into the view's (the world's pose stack is not turned to the camera since 1.21).
        Matrix4f toView = ViewSpace.toView(pose.last().pose(), gui);
        Matrix4f toModel = new Matrix4f(toView).invert();
        Vector3f tip = new Vector3f(RodLayout.TIP);
        if (bend != null) {
            bend.apply(tip);
        }
        Vector3f eye = gui ? toModel.transformPosition(toView.transformPosition(new Vector3f(tip)).add(0.0F, 0.0F, GUI_EYE))
                : toModel.transformPosition(new Vector3f());
        LineRibbon line = new LineRibbon(buffers.getBuffer(FishingRenderTypes.LINE), pose.last().pose(), eye, light,
                DyeRamps.of(parts.lineColor()), parts.lineStyle(), RodLayout.LINE_WIDTH);
        if (parts.reel() != null) {
            // From where it leaves this reel along the guides to the tip; without a reel the line is tied to the tip and starts there.
            Vector3f[] path = new Vector3f[RodLayout.LINE_PATH.length];
            path[0] = new Vector3f(RodAssets.reelExit(parts.reel()));
            for (int i = 1; i < path.length; i++) {
                path[i] = new Vector3f(RodLayout.LINE_PATH[i]);
            }
            if (bend != null) {
                for (Vector3f point : path) {
                    bend.apply(point);
                }
            }
            line.path(path);
        }
        if (rod.cast && !gui) {
            RodTips.record(holder, context, toView, tip);
        }
        if (!rod.cast || CastMotion.holding(holder)) {
            // Uncast, and while the rod swings back to cast: the line hangs as a rope from the tip (Hanging).
            Hanging.dangle(pose, buffers, line, parts, gui ? null : holder, context, stack, toView, toModel, tip, eye, light, overlay);
        }
        if (rod.crankApart()) {
            Hanging.crank(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), rod.crank, CastMotion.crank(holder, partialTick), light,
                    overlay);
        }
        pose.popPose();
    }
}
