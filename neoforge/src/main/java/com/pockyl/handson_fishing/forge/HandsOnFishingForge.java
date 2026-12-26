package com.pockyl.handson_fishing.forge;

import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerCommand;
import com.pockyl.handson_fishing.angler.AnglerNetwork;
import com.pockyl.handson_fishing.angler.FirstSteps;
import com.pockyl.handson_fishing.angler.FishGuide;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.angler.Release;
import com.pockyl.handson_fishing.client.FishingClient;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.LavaFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.hands.HandsNetwork;
import com.pockyl.handson_fishing.life.Feed;
import com.pockyl.handson_fishing.life.FishLife;
import com.pockyl.handson_fishing.life.LifeCommand;
import com.pockyl.handson_fishing.loot.RetiredRodsLoot;
import com.pockyl.handson_fishing.registry.FishingComponents;
import com.pockyl.handson_fishing.registry.FishingEntities;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.registry.FishingParticles;
import com.pockyl.handson_fishing.registry.FishingRecipes;
import com.pockyl.handson_fishing.registry.FishingSounds;
import com.pockyl.handson_fishing.rod.RetiredRods;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.station.JournalStation;
import com.pockyl.handson_fishing.station.RodStation;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.FishByHand;
import com.pockyl.handson_fishing.tackle.LeavingFish;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleNetwork;

/** NeoForge entry point. */
@Mod(HandsOnFishing.MOD_ID)
public final class HandsOnFishingForge {
    public HandsOnFishingForge(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        HandsOnFishing.init(ModList.get()::isLoaded, FMLPaths.CONFIGDIR.get());
        FishingEntities.register(modBus);
        FishingComponents.register(modBus);
        FishingItems.register(modBus);
        FishingSounds.register(modBus);
        FishingParticles.register(modBus);
        FishingRecipes.register(modBus);
        Config.register(container);
        NeoForge.EVENT_BUS.addListener(LiveFish::onJoin);
        NeoForge.EVENT_BUS.addListener(LiveFish::onDespawn);
        RetiredRodsLoot.register(modBus);
        modBus.addListener(RetiredRods::hideFromTabs);
        Aquaculture.register(modBus);
        Starcatcher.register(modBus);
        LavaFishing.register();
        RodStation.register();
        JournalStation.register();
        AnglerNetwork.register(modBus);
        TackleNetwork.register(modBus);
        HandsNetwork.register(modBus);
        NeoForge.EVENT_BUS.addListener(AnglerNetwork::onLogin);
        NeoForge.EVENT_BUS.addListener(AnglerNetwork::onRespawn);
        NeoForge.EVENT_BUS.addListener(AnglerNetwork::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(FishTraits::onAddReloadListener);
        NeoForge.EVENT_BUS.addListener(FishTraits::onServerStarted);
        NeoForge.EVENT_BUS.addListener(FishGuide::onTagsUpdated);
        NeoForge.EVENT_BUS.addListener(AnglerCommand::onRegister);
        NeoForge.EVENT_BUS.addListener(Release::onUse);
        NeoForge.EVENT_BUS.addListener(RodItem::onUse);
        NeoForge.EVENT_BUS.addListener(Hints::onTick);
        NeoForge.EVENT_BUS.addListener(Hints::onLogin);
        NeoForge.EVENT_BUS.addListener(Hints::onLogout);
        NeoForge.EVENT_BUS.addListener(com.pockyl.handson_fishing.compat.OldAquacultureData::onTick);
        NeoForge.EVENT_BUS.addListener(com.pockyl.handson_fishing.compat.OldAquacultureData::onOpen);
        NeoForge.EVENT_BUS.addListener(FirstSteps::onCrafted);
        NeoForge.EVENT_BUS.addListener(FirstSteps::onAdvancement);
        NeoForge.EVENT_BUS.addListener(FishByHand::onAttack);
        NeoForge.EVENT_BUS.addListener(FishByHand::onDrops);
        NeoForge.EVENT_BUS.addListener(FishByHand::onJoin);
        NeoForge.EVENT_BUS.addListener(LeavingFish::onTick);
        NeoForge.EVENT_BUS.addListener(AnglerLink::onTick);
        NeoForge.EVENT_BUS.addListener(AnglerLink::onLogout);
        NeoForge.EVENT_BUS.addListener(AnglerLink::onStopping);
        // Nothing of a stopped server or an unloaded level is kept: a world left in singleplayer would stay in memory.
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            AnglerLink.clearServer();
            LeavingFish.clear();
            Hints.clear();
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof Level level) {
                AnglerLink.forgetLevel(level);
            }
        });
        NeoForge.EVENT_BUS.addListener(FishLife::onJoin);
        NeoForge.EVENT_BUS.addListener(Feed::onJoin);
        NeoForge.EVENT_BUS.addListener(FishLife::onLeave);
        NeoForge.EVENT_BUS.addListener(FishLife::onLevelTick);
        NeoForge.EVENT_BUS.addListener(LifeCommand::onRegister);
        com.pockyl.handson_fishing.gametest.FishingGameTests.register(modBus);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            FishingClient.init(modBus);
        }
    }
}
