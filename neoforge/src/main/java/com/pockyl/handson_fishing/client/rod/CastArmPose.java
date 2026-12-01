package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

/**
 * 1.21.1 line: the arm's pose for a cast is an extension of {@code HumanoidModel.ArmPose} ({@code META-INF/enumextensions.json}),
 * which reads its arguments from this proxy. Kept in a class of its own: the enum loads it while it is made.
 */
public final class CastArmPose {
    /** How much further forward than the rod's arm the free arm reaches (radians), and how far in across the body. */
    private static final float FREE_FORWARD = 0.5F;
    private static final float FREE_IN = 1.25F;

    public static final EnumProxy<HumanoidModel.ArmPose> PROXY = new EnumProxy<>(HumanoidModel.ArmPose.class, true, true,
            (IArmPoseTransformer) (model, entity, arm) -> {
                ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
                ModelPart free = arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
                float offset = 0.0F;
                // 1.21.11: the pose is given the player's render state; the player is found by its id.
                net.minecraft.world.entity.Entity found = entity instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState avatar
                        && Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getEntity(avatar.id) : null;
                if (found instanceof Player player) {
                    CastMotion.HandPose cast = CastMotion.pose(player,
                            Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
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

    private CastArmPose() {
    }
}
