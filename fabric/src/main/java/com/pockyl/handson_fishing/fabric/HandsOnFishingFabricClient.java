package com.pockyl.handson_fishing.fabric;

import net.fabricmc.api.ClientModInitializer;

import com.pockyl.handson_fishing.client.HandsOnFishingClient;

/** Fabric client entry point. */
public final class HandsOnFishingFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HandsOnFishingClient.init();
    }
}
