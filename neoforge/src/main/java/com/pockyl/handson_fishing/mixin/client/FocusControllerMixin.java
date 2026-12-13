package com.pockyl.handson_fishing.mixin.client;

import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.focus.FocusController;
import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * The rod's scene without its dark backdrop when the client config turns it off ({@code rod_backdrop}). Diegesis draws a scene with
 * a backdrop after the whole level, and in some packs another mod hid the rod there in first person (Discord, 2026-12-11); without
 * the backdrop the scene is drawn with the world's entities, as every scene without one is. The rig is the only place Diegesis reads
 * the backdrop from, so the scene file and resource packs keep their say over everything else.
 */
@Mixin(value = FocusController.class, remap = false)
abstract class FocusControllerMixin {
    @Unique
    private static final ResourceLocation handson_fishing$ROD = HandsOnFishing.id("rod");

    @Shadow
    private ClientStation station;

    /** The last rig asked for and its copy without the backdrop: the rig is read several times a frame. */
    @Unique
    private CameraRig handson_fishing$source;
    @Unique
    private CameraRig handson_fishing$plain;

    @Inject(method = "rig", at = @At("RETURN"), cancellable = true, require = 0)
    private void handson_fishing$rodBackdrop(CallbackInfoReturnable<CameraRig> cir) {
        CameraRig rig = cir.getReturnValue();
        if (rig == null || rig.backdrop().isEmpty() || station == null || !handson_fishing$ROD.equals(station.type().id())
                || Config.rodBackdrop()) {
            return;
        }
        if (rig != handson_fishing$source) {
            handson_fishing$source = rig;
            handson_fishing$plain = new CameraRig(rig.position(), rig.target(), rig.fov(), rig.transition(), rig.inventory(), rig.glances(),
                    rig.seats(), rig.neighbors(), rig.keepWidth(), rig.interactiveAt(), rig.heldFrom(), rig.orbit(), Optional.empty());
        }
        cir.setReturnValue(handson_fishing$plain);
    }
}
