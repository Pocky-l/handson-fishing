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
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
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
    /**
     * Made with this class, when the rod item registers. Forge grows the enum at runtime, but HumanoidModel's switch over arm
     * poses keeps the size the enum had when that switch first ran: a pose made later (on the first cast) crashed every
     * render of a fishing player with an ArrayIndexOutOfBoundsException once anything humanoid had been drawn before.
     */
    private static final HumanoidModel.ArmPose CAST = Pose.CAST;
    /** Where the rod turns in first person, below the item's centre: about the grip. */
    private static final float GRIP_BELOW = 0.3F;

    private RodHands() {
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack, float partialTick,
            float equipProcess, float swingProcess) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        CastMotion.HandPose cast = CastMotion.pose(player, partialTick);
        if (cast == null) {
            float sqrt = Mth.sqrt(swingProcess);
            pose.translate(side * -0.4F * Mth.sin(sqrt * Mth.PI), 0.2F * Mth.sin(sqrt * Mth.TWO_PI), -0.2F * Mth.sin(swingProcess * Mth.PI));
            pose.translate(side * 0.56F, -0.52F + equipProcess * -0.6F, -0.72F);
            float early = Mth.sin(swingProcess * swingProcess * Mth.PI);
            pose.mulPose(Axis.YP.rotationDegrees(side * (45.0F + early * -20.0F)));
            float late = Mth.sin(sqrt * Mth.PI);
            pose.mulPose(Axis.ZP.rotationDegrees(side * late * -20.0F));
            pose.mulPose(Axis.XP.rotationDegrees(late * -80.0F));
            pose.mulPose(Axis.YP.rotationDegrees(side * -45.0F));
            return true;
        }
        // The cast replaces the re-equip dip and the swing: the rod is in the hand all along.
        pose.translate(side * 0.56F, -0.52F + cast.lift(), -0.72F + cast.back());
        pose.translate(0.0F, -GRIP_BELOW, 0.0F);
        // Toward a hooked fish off to the side: a positive yaw is to the right, a turn about Y the other way in view space.
        pose.mulPose(Axis.YP.rotationDegrees(-cast.yaw()));
        pose.mulPose(Axis.XP.rotationDegrees(cast.pitch()));
        // A roll leans the tip in toward the middle of the view.
        pose.mulPose(Axis.ZP.rotationDegrees(side * (cast.pitch() * 0.12F + cast.roll())));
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
        if (!AnglerLink.fishing(player) && CastMotion.pose(player, Minecraft.getInstance().getFrameTime()) == null) {
            return null;
        }
        return CAST;
    }

    /** The arm's pose for a cast, made with {@link RodHands}. */
    private static final class Pose {
        /** How much further forward than the rod's arm the free arm reaches (radians), and how far in across the body. */
        private static final float FREE_FORWARD = 0.5F;
        private static final float FREE_IN = 1.25F;
        static final HumanoidModel.ArmPose CAST = HumanoidModel.ArmPose.create("HANDSON_FISHING_CAST", true, (model, entity, arm) -> {
            ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
            ModelPart free = arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
            float offset = 0.0F;
            if (entity instanceof Player player) {
                CastMotion.HandPose cast = CastMotion.pose(player, Minecraft.getInstance().getFrameTime());
                if (cast != null) {
                    offset = cast.arm();
                }
            }
            // Vanilla's pose for an item in the hand, then the cast's lift or swing.
            part.xRot = part.xRot * 0.5F - Mth.PI / 10.0F + offset;
            part.yRot = 0.0F;
            // The free hand rests on the reel, in front of the body under the rod's grip, and follows the rod's swing.
            int side = arm == HumanoidArm.RIGHT ? 1 : -1;
            free.xRot = part.xRot - FREE_FORWARD;
            free.yRot = side * FREE_IN;
            free.zRot = 0.0F;
        });
    }
}
