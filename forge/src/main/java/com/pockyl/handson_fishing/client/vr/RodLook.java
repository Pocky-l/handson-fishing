package com.pockyl.handson_fishing.client.vr;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.pockyl.diegesis.api.client.HandLook;
import com.pockyl.diegesis.api.client.WorldHand;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.client.rod.RodExtras;

/** Draws our rods in tracked hands (VR), each where {@link HeldRod} has it. */
public final class RodLook implements HandLook {
    @Override
    public boolean draws(InteractionHand hand, ItemStack stack) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && RodExtras.draws(stack, player);
    }

    @Override
    public void frame(WorldHand hand, ItemStack stack, float partialTick) {
        HeldRod.beforeHands(partialTick);
    }

    @Override
    public void draw(WorldHand hand, ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        LocalPlayer player = Minecraft.getInstance().player;
        HeldRod rod = HeldRod.in(hand.hand());
        if (player == null || rod == null) {
            return;
        }
        Matrix4f place = pose.last().pose();
        // From the hand as it is drawn now to the rod as it was worked out for this frame, which the line in the world left from.
        place.mul(new Matrix4f().rotation(hand.rotation()).scale(WorldHands.scale()).invert())
                .translate(rod.palm().subtract(hand.position()).toVector3f())
                .mul(rod.toWorld());
        Matrix3f normal = new Matrix3f(place);
        pose.last().normal().set(normal.scale(1.0F / normal.getColumn(1, new Vector3f()).length()));
        Vector3f viewer = rod.toModel().transformPosition(rod.viewer(rod.tip()).subtract(rod.palm()).toVector3f());
        RodExtras.inHand(stack, player, hand.hand(), pose, rod.left(), buffers, light, rod.bend(), viewer);
        HeldRod.drawn();
    }
}
