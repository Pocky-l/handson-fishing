package com.pockyl.handson_fishing.client.journal;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.registry.FishingItems;

/**
 * The open journal in the hand of another player who reads it. The library takes a thing out of its holder's hand while the scene has
 * that thing in it, for everyone; the journal's scene is seen by its reader alone, so the others would see empty hands. It lies in the
 * hand as the game lays any item there.
 */
public final class ReaderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    /** The book a player reads and the arm it is in, kept in their render state as it is made. */
    private record Read(HumanoidArm arm, ItemStackRenderState book) {
    }

    private static final ContextKey<Read> READ = new ContextKey<>(HandsOnFishing.id("journal_read"));

    private ReaderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer);
    }

    public static void register(EntityRenderersEvent.AddLayers event) {
        for (PlayerModelType skin : event.getSkins()) {
            AvatarRenderer<AbstractClientPlayer> renderer = event.getPlayerRenderer(skin);
            if (renderer != null) {
                renderer.addLayer(new ReaderLayer(renderer));
            }
        }
    }

    /** Notes in a player's render state, as it is made, the book they read. */
    public static void extract(LivingEntity entity, LivingEntityRenderState state) {
        if (entity instanceof AbstractClientPlayer player) {
            state.setRenderData(READ, read(player));
        }
    }

    private static Read read(AbstractClientPlayer player) {
        if (player == Minecraft.getInstance().player) {
            return null;
        }
        for (HumanoidArm arm : HumanoidArm.values()) {
            ItemStack stack = player.getItemHeldByArm(arm);
            if (stack.is(FishingItems.JOURNAL.get()) && DiegesisClient.heldStation(stack).isPresent()) {
                ItemStackRenderState book = new ItemStackRenderState();
                Minecraft.getInstance().getItemModelResolver().updateForLiving(book, stack, arm == HumanoidArm.LEFT
                        ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, player);
                return new Read(arm, book);
            }
        }
        return null;
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float headYaw, float headPitch) {
        Read read = state.getRenderData(READ);
        if (read == null) {
            return;
        }
        pose.pushPose();
        getParentModel().translateToHand(state, read.arm, pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.translate((read.arm == HumanoidArm.LEFT ? -1.0F : 1.0F) / 16.0F, 0.125F, -0.625F);
        read.book.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        pose.popPose();
    }
}
