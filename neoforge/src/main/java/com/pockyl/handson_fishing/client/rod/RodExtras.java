package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.Ramp;
import com.pockyl.handson_fishing.look.RodLayout;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.tackle.AnglerLink;

import java.util.ArrayList;
import java.util.List;

/**
 * What code adds over a composed rod wherever it is drawn: the line along the rod from the reel (none without a reel: the line is
 * tied to the tip) and, while it is not cast, what hangs from the tip ({@link Hanging}: the line as a rope, the float, the hook
 * under it, the bait on the hook), and the reel's crank while it turns. In an inventory slot, and in the hand of
 * an entity drawn on a screen, "down" is the screen's, in a book the page's ({@link PagePicture}), and nothing swings. A rod without a line has none of it.
 */
public final class RodExtras {
    /** Who holds the item being drawn, if anyone: told by the item renderer around each held item. */
    @Nullable
    private static LivingEntity holder;
    /** How far the eye is put in front of an inventory slot or a page: the view there is taken straight on. */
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

    /**
     * Whether the pose of an item drawn in {@code context} is the view's already: only a GUI slot. The first-person hands are not:
     * since 1.21 the game turns their pose back by the camera's turn and puts that turn into the model-view matrix, as in the world.
     */
    private static boolean viewSpace(ItemDisplayContext context) {
        return context == ItemDisplayContext.GUI;
    }

    /** Whether {@code stack}, in {@code holder}'s hands, is drawn by the mod: one of its rods, or a retired one it remodels. */
    public static boolean draws(ItemStack stack, LivingEntity holder) {
        return stack.getItem() instanceof FishingRodItem && composed(stack, holder) != null;
    }

    @Nullable
    private static ComposedRod composed(ItemStack stack, LivingEntity holder) {
        return RodParts.of(stack) != null
                && Minecraft.getInstance().getItemRenderer().getModel(stack, holder.level(), holder, 0) instanceof ComposedRod rod ? rod : null;
    }

    /**
     * The rod in a tracked hand of {@code angler} (VR), drawn whole where the hand has it, with all that is on it: the hand is its
     * pose, so neither the owner's placement for a flat screen nor the cast's motion counts. Called once for each eye.
     *
     * @param hand   the hand it is in: each hand's line hangs by itself
     * @param pose   in the rod's model pixels
     * @param mirror whether that pose mirrors the rod (the left hand's)
     * @param viewer what hangs from the tip turns its face to this point (the rod's pixels), the same one for both eyes
     * @param rig    what hangs from the line, while the rod is built and it hangs at the hand
     */
    public static void inHand(ItemStack stack, Player angler, InteractionHand hand, PoseStack pose, boolean mirror, MultiBufferSource buffers,
            int light, @Nullable RodBend bend, Vector3f viewer, HandRig rig) {
        ComposedRod rod = composed(stack, angler);
        RodParts parts = RodParts.of(stack);
        if (rod == null || parts == null) {
            return;
        }
        holder = angler;
        try {
            inHand(rod, parts, stack, angler, hand, pose, mirror, buffers, light, bend, viewer, rig);
        } finally {
            holder = null;
        }
    }

    private static void inHand(ComposedRod rod, RodParts parts, ItemStack stack, Player angler, InteractionHand hand, PoseStack pose,
            boolean mirror, MultiBufferSource buffers, int light, @Nullable RodBend bend, Vector3f viewer, HandRig rig) {
        int overlay = OverlayTexture.NO_OVERLAY;
        MultiBufferSource faces = mirror ? type -> new MirroredQuads(buffers.getBuffer(type)) : buffers;
        VertexConsumer body = ItemRenderer.getFoilBufferDirect(buffers, Sheets.translucentCullBlockSheet(), true, stack.hasFoil());
        if (mirror) {
            body = new MirroredQuads(body);
        }
        if (bend != null) {
            bend.draw(pose, body, rod.drawn(), stack, light, overlay);
        } else {
            straight(pose, body, rod.drawn(), stack, light, overlay);
        }
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        if (parts.line()) {
            Matrix4f toView = ViewSpace.toView(pose.last().pose(), false);
            Matrix4f toModel = new Matrix4f(toView).invert();
            Vector3f tip = new Vector3f(RodLayout.TIP);
            if (bend != null) {
                bend.apply(tip);
            }
            Ramp tones = TackleRenderer.strained(DyeRamps.of(parts.lineColor()), rod.cast ? AnglerLink.of(angler) : null, partialTick);
            LineRibbon line = new LineRibbon(buffers.getBuffer(FishingRenderTypes.LINE), pose.last().pose(),
                    toModel.transformPosition(new Vector3f()), light, tones, parts.lineStyle(), RodLayout.LINE_WIDTH);
            if (!rig.away()) {
                Hanging.rigged(pose, faces, line, parts, rig, parts.reel() == null ? List.of() : along(parts.reel(), bend, rig), viewer, light,
                        overlay);
            } else if (parts.reel() != null) {
                line.path(along(parts.reel(), bend));
            }
            if (rig.away() && (!rod.cast || CastMotion.holding(angler))) {
                Hanging.dangle(pose, faces, line, parts, angler, Hanging.context(hand), null, stack, toView, toModel, tip, viewer, light,
                        overlay);
            }
        }
        if (rod.crankApart()) {
            Hanging.crank(pose, faces.getBuffer(Sheets.cutoutBlockSheet()), rod.crank, CastMotion.crank(angler, partialTick), light, overlay);
        }
    }

    /**
     * The buffers of a scene for a rod drawn in it by {@link #inHand}: solid, in a sheet that writes its depth. A scene keeps the
     * item sheet for what is see-through and draws that last, tested but not written, where an enchantment's glint finds no depth.
     */
    public static MultiBufferSource solid(MultiBufferSource scene) {
        return type -> scene.getBuffer(type == Sheets.translucentCullBlockSheet() ? Sheets.cutoutBlockSheet() : type);
    }

    /**
     * A part's model see-through where it would go on a rod in a tracked hand, in the rod's model pixels.
     *
     * @param at where it hangs from and {@code up} the way it hangs; null for a part of the rod itself
     * @param alpha 0 to 255
     */
    public static void ghost(PoseStack pose, boolean mirror, MultiBufferSource buffers, ResourceLocation model, @Nullable Vector3f at,
            @Nullable Vector3f up, Vector3f viewer, int alpha) {
        VertexConsumer out = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        Hanging.ghost(pose, mirror ? new MirroredQuads(out) : out, model, at, up, viewer, alpha);
    }

    /** The rod's own quads as they are, with the item's colours; the pose in model pixels. */
    private static void straight(PoseStack pose, VertexConsumer out, List<BakedQuad> quads, ItemStack stack, int light, int overlay) {
        pose.pushPose();
        pose.scale(16.0F, 16.0F, 16.0F);
        for (BakedQuad quad : quads) {
            int colour = quad.isTinted() ? Minecraft.getInstance().getItemColors().getColor(stack, quad.getTintIndex()) : -1;
            out.putBulkData(pose.last(), quad, (colour >> 16 & 255) / 255.0F, (colour >> 8 & 255) / 255.0F, (colour & 255) / 255.0F, 1.0F,
                    light, overlay);
        }
        pose.popPose();
    }

    /** The line from where it leaves this reel along the guides to the tip. */
    private static Vector3f[] along(String reel, @Nullable RodBend bend) {
        Vector3f[] path = new Vector3f[RodLayout.LINE_PATH.length];
        path[0] = new Vector3f(RodAssets.reelExit(reel));
        for (int i = 1; i < path.length; i++) {
            path[i] = new Vector3f(RodLayout.LINE_PATH[i]);
        }
        if (bend != null) {
            for (Vector3f point : path) {
                bend.apply(point);
            }
        }
        return path;
    }

    /** The same while the rod is built in a tracked hand: only as far as the line runs on the blank then. */
    private static List<Vector3f> along(String reel, @Nullable RodBend bend, HandRig rig) {
        Vector3f[] whole = along(reel, bend);
        List<Vector3f> path = new ArrayList<>(whole.length);
        for (int i = 0; i < whole.length; i++) {
            if (i == 0 || rig.through(RodLayout.LINE_PATH[i][1])) {
                path.add(whole[i]);
            }
        }
        return path;
    }

    /** Called by the item renderer after it drew an item's model, with the pose still in the model's space. */
    public static void afterModel(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay, BakedModel model) {
        if (!(model instanceof ComposedRod rod)) {
            return;
        }
        RodParts parts = RodParts.of(stack);
        if (parts == null) {
            return;
        }
        RodBend bend = null;
        if (rod.bends(context)) {
            pose.pushPose();
            pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
            bend = RodBend.of(holder, ViewSpace.toView(pose.last().pose(), viewSpace(context)).invert(),
                    Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
            if (bend != null) {
                // With the glint, as the item renderer gives it to the straight rod.
                VertexConsumer body = ItemRenderer.getFoilBufferDirect(buffers, Sheets.cutoutBlockSheet(), true, stack.hasFoil());
                bend.draw(pose, body, rod.drawn(), stack, light, overlay);
            }
            pose.popPose();
        }
        if (!parts.line()) {
            // A reel just put on in the rod's scene turns its crank before any line is on.
            if (rod.crankApart()) {
                pose.pushPose();
                pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
                Hanging.crank(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), rod.crank,
                        CastMotion.crank(holder, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true)), light, overlay);
                pose.popPose();
            }
            return;
        }
        boolean gui = context == ItemDisplayContext.GUI;
        Minecraft minecraft = Minecraft.getInstance();
        float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        pose.pushPose();
        // From here on, in the rod's model pixels.
        pose.scale(1.0F / 16.0F, 1.0F / 16.0F, 1.0F / 16.0F);
        // The pose's own space turned into the view's (the world's pose stack is not turned to the camera since 1.21).
        Matrix4f toView = ViewSpace.toView(pose.last().pose(), viewSpace(context));
        Matrix4f toModel = new Matrix4f(toView).invert();
        Vector3f tip = new Vector3f(RodLayout.TIP);
        if (bend != null) {
            bend.apply(tip);
        }
        PagePicture page = context == ItemDisplayContext.NONE && PagePicture.pressed(toView) ? rod.onPage() : null;
        boolean picture = gui || page != null;
        Vector3f down = null;
        Vector3f eye;
        if (page != null) {
            down = page.down();
            eye = new Vector3f(page.front()).mul(GUI_EYE).add(tip);
        } else if (gui) {
            // The GUI's pose turns y over: its screen's down is +y there.
            down = toModel.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
            eye = toModel.transformPosition(toView.transformPosition(new Vector3f(tip)).add(0.0F, 0.0F, GUI_EYE));
        } else if (RodTips.flat() && !Hanging.shadowPass()) {
            // In the hand of an entity on a screen (the inventory's doll): the camera of the world says nothing there.
            Matrix4f fromScreen = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).mul(toView).invert();
            down = fromScreen.transformDirection(new Vector3f(0.0F, -1.0F, 0.0F)).normalize();
            eye = fromScreen.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F)).normalize(GUI_EYE).add(tip);
        } else {
            eye = toModel.transformPosition(new Vector3f());
        }
        LineRibbon line = new LineRibbon(buffers.getBuffer(FishingRenderTypes.LINE), pose.last().pose(), eye, light,
                DyeRamps.of(parts.lineColor()), parts.lineStyle(), RodLayout.LINE_WIDTH);
        if (parts.reel() != null) {
            // Without a reel the line is tied to the tip and starts there.
            line.path(along(parts.reel(), bend));
        }
        if (rod.cast && !picture) {
            RodTips.record(holder, context, toView, tip);
        }
        if (!rod.cast || CastMotion.holding(holder)) {
            // Uncast, and while the rod swings back to cast: the line hangs as a rope from the tip (Hanging).
            Hanging.dangle(pose, buffers, line, parts, picture ? null : holder, context, down, stack, toView, toModel, tip, eye, light,
                    overlay);
        }
        if (rod.crankApart()) {
            Hanging.crank(pose, buffers.getBuffer(Sheets.cutoutBlockSheet()), rod.crank, CastMotion.crank(holder, partialTick), light,
                    overlay);
        }
        pose.popPose();
    }
}
