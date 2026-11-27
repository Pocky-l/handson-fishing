package com.pockyl.handson_fishing.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.HandsOnFishingClient;

/** Forge entry point. */
@Mod(HandsOnFishing.MOD_ID)
public final class HandsOnFishingForge {
    public HandsOnFishingForge() {
        HandsOnFishing.init(ModList.get()::isLoaded, FMLPaths.CONFIGDIR.get());
        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> HandsOnFishingClient::init);
    }
}
