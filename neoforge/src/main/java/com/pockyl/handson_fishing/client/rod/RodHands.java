package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.tackle.AnglerLink;

/**
 * The rod in the hands while it casts, plays a fish and reels in ({@link CastMotion#pose}): in first person the whole rod tilts
 * back and swings forward about the grip (and leans toward a hooked fish), in third person the arm lifts and swings the same
 * way, the free hand on the reel (the arm pose is two-handed). The rod itself never bends. At rest both are vanilla's (the first-person arm transform and attack swing are vanilla's
 * own, copied).
 */
public final class RodHands implements IClientItemExtensions {
    public static final RodHands EXTENSIONS = new RodHands();
    /** Where the rod turns in first person, below the item's centre: about the grip. */
    private static final float GRIP_BELOW = 0.3F;

    private RodHands() {
    }

    @Override
    public boolean applyCustomHandTransform(PoseStack pose, net.minecraft.client.renderer.state.level.PlayerRenderState state, HumanoidArm arm,
            ItemStack stack, float partialTick, float equipProcess, float swingProcess) {
        // 26.3: the hand's transform is given the player's render state; first-person hands are always the local player's.
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        CastMotion.HandPose cast = CastMotion.pose(player, partialTick);
        if (cast == null) {
            float sqrt = Mth.sqrt(swingProcess);
            pose.translate(side * -0.4F * Mth.sin(sqrt * Mth.PI), 0.2F * Mth.sin(sqrt * Mth.TWO_PI), -0.2F * Mth.sin(swingProcess * Mth.PI));
            pose.translate(side * 0.56F, -0.52F + equipProcess * -0.6F, -0.72F);
            float early = Mth.sin(swingProcess * swingProcess * Mth.PI);
            pose.rotate(Axis.YP.rotationDegrees(side * (45.0F + early * -20.0F)));
            float late = Mth.sin(sqrt * Mth.PI);
            pose.rotate(Axis.ZP.rotationDegrees(side * late * -20.0F));
            pose.rotate(Axis.XP.rotationDegrees(late * -80.0F));
            pose.rotate(Axis.YP.rotationDegrees(side * -45.0F));
            return true;
        }
        // The cast replaces the re-equip dip and the swing: the rod is in the hand all along.
        pose.translate(side * 0.56F, -0.52F + cast.lift(), -0.72F + cast.back());
        pose.translate(0.0F, -GRIP_BELOW, 0.0F);
        // Toward a hooked fish off to the side: a positive yaw is to the right, a turn about Y the other way in view space.
        pose.rotate(Axis.YP.rotationDegrees(-cast.yaw()));
        pose.rotate(Axis.XP.rotationDegrees(cast.pitch()));
        // A roll leans the tip in toward the middle of the view.
        pose.rotate(Axis.ZP.rotationDegrees(side * (cast.pitch() * 0.12F + cast.roll())));
        pose.translate(0.0F, GRIP_BELOW, 0.0F);
        return true;
    }

    @Nullable
    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        if (!(entity instanceof Player player)) {
            return null;
        }
        // While casting, and all the while the line is out: then the free hand holds the reel.
        if (!AnglerLink.fishing(player) && CastMotion.pose(player, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true)) == null) {
            return null;
        }
        return Pose.CAST;
    }

    /** The arm's pose for a cast, made once on first use. */
    private static final class Pose {
        static final HumanoidModel.ArmPose CAST = CastArmPose.PROXY.getValue();
    }
}
