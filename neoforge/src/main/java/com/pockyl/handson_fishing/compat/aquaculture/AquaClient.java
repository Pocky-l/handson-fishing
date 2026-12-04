package com.pockyl.handson_fishing.compat.aquaculture;

import com.google.common.reflect.TypeToken;
import com.teammetallurgy.aquaculture.client.renderer.entity.FishMountRenderer;
import com.teammetallurgy.aquaculture.entity.FishMountEntity;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

import com.pockyl.handson_fishing.client.FishLook;

/** Client side of {@link AquaBridge}: reached only when Aquaculture is installed. */
public final class AquaClient {
    private AquaClient() {
    }

    /** A mounted fish's scale by its weight, kept in the mount's render state. */
    public static void registerRenderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.<FishMountEntity, EntityRenderState>registerEntityModifier(new TypeToken<FishMountRenderer<?>>() {
        }, (mount, state) -> state.setRenderData(FishLook.MOUNT_SCALE, FishLook.mountScale(mount.getItem())));
    }
}
