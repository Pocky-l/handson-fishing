package com.pockyl.handson_fishing.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

import com.pockyl.handson_fishing.HandsOnFishing;

/** Fabric entry point, on both sides. */
public final class HandsOnFishingFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        HandsOnFishing.init(FabricLoader.getInstance()::isModLoaded, FabricLoader.getInstance().getConfigDir());
    }
}
