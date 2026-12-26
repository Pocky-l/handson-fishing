package com.pockyl.handson_fishing.forge;

import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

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
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.HybridAquatic;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.gametest.AnglerModsTests;
import com.pockyl.handson_fishing.gametest.AquacultureTests;
import com.pockyl.handson_fishing.gametest.LavaFishingTests;
import com.pockyl.handson_fishing.gametest.HybridAquaticTests;
import com.pockyl.handson_fishing.gametest.LilisTests;
import com.pockyl.handson_fishing.gametest.FarmersDelightTests;
import com.pockyl.handson_fishing.gametest.StardewFishingTests;
import com.pockyl.handson_fishing.gametest.NetherDepthsTests;
import com.pockyl.handson_fishing.gametest.LavaTests;
import com.pockyl.handson_fishing.gametest.OtherFishTests;
import com.pockyl.handson_fishing.gametest.StarcatcherLifeTests;
import com.pockyl.handson_fishing.gametest.StarcatcherTests;
import com.pockyl.handson_fishing.gametest.TideLifeTests;
import com.pockyl.handson_fishing.gametest.TideTests;
import com.pockyl.handson_fishing.gametest.TogetherTests;
import com.pockyl.handson_fishing.hands.HandsNetwork;
import com.pockyl.handson_fishing.life.Feed;
import com.pockyl.handson_fishing.life.FishLife;
import com.pockyl.handson_fishing.life.LifeCommand;
import com.pockyl.handson_fishing.loot.RetiredRodsLoot;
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

/** Forge entry point. */
@Mod(HandsOnFishing.MOD_ID)
public final class HandsOnFishingForge {
    public HandsOnFishingForge() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        HandsOnFishing.init(ModList.get()::isLoaded, FMLPaths.CONFIGDIR.get());
        FishingEntities.ENTITY_TYPES.register(modBus);
        FishingItems.register(modBus);
        FishingSounds.register(modBus);
        FishingParticles.register(modBus);
        FishingRecipes.register(modBus);
        Config.register();
        MinecraftForge.EVENT_BUS.addListener(LiveFish::onJoin);
        MinecraftForge.EVENT_BUS.addListener(LiveFish::onDespawn);
        RetiredRodsLoot.register(modBus);
        modBus.addListener(RetiredRods::hideFromTabs);
        Aquaculture.register(modBus);
        Starcatcher.register(modBus);
        Tide.register(modBus);
        HybridAquatic.register(modBus);
        modBus.addListener(AquacultureTests::register);
        modBus.addListener(AnglerModsTests::register);
        modBus.addListener(TogetherTests::register);
        modBus.addListener(OtherFishTests::register);
        modBus.addListener(TideTests::register);
        modBus.addListener(StarcatcherTests::register);
        modBus.addListener(LavaTests::register);
        modBus.addListener(LavaFishingTests::register);
        modBus.addListener(LilisTests::register);
        modBus.addListener(NetherDepthsTests::register);
        modBus.addListener(FarmersDelightTests::register);
        modBus.addListener(StardewFishingTests::register);
        modBus.addListener(HybridAquaticTests::register);
        modBus.addListener(TideLifeTests::register);
        modBus.addListener(StarcatcherLifeTests::register);
        RodStation.register();
        JournalStation.register();
        AnglerNetwork.register();
        TackleNetwork.register();
        HandsNetwork.register();
        MinecraftForge.EVENT_BUS.addListener(AnglerNetwork::onLogin);
        MinecraftForge.EVENT_BUS.addListener(AnglerNetwork::onRespawn);
        MinecraftForge.EVENT_BUS.addListener(AnglerNetwork::onDatapackSync);
        MinecraftForge.EVENT_BUS.addListener(FishTraits::onAddReloadListener);
        MinecraftForge.EVENT_BUS.addListener(FishTraits::onServerStarted);
        MinecraftForge.EVENT_BUS.addListener(FishGuide::onTagsUpdated);
        MinecraftForge.EVENT_BUS.addListener(AnglerCommand::onRegister);
        MinecraftForge.EVENT_BUS.addListener(Release::onUse);
        MinecraftForge.EVENT_BUS.addListener(RodItem::onUse);
        MinecraftForge.EVENT_BUS.addListener(Hints::onTick);
        MinecraftForge.EVENT_BUS.addListener(Hints::onLogin);
        MinecraftForge.EVENT_BUS.addListener(Hints::onLogout);
        MinecraftForge.EVENT_BUS.addListener(FirstSteps::onCrafted);
        MinecraftForge.EVENT_BUS.addListener(FirstSteps::onAdvancement);
        MinecraftForge.EVENT_BUS.addListener(FishByHand::onAttack);
        MinecraftForge.EVENT_BUS.addListener(FishByHand::onDrops);
        MinecraftForge.EVENT_BUS.addListener(FishByHand::onJoin);
        MinecraftForge.EVENT_BUS.addListener(LeavingFish::onTick);
        MinecraftForge.EVENT_BUS.addListener(AnglerLink::onTick);
        MinecraftForge.EVENT_BUS.addListener(AnglerLink::onLogout);
        MinecraftForge.EVENT_BUS.addListener(AnglerLink::onStopping);
        // Nothing of a stopped server or an unloaded level is kept: a world left in singleplayer would stay in memory.
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            AnglerLink.clearServer();
            LeavingFish.clear();
            Hints.clear();
        });
        MinecraftForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof Level level) {
                AnglerLink.forgetLevel(level);
            }
        });
        MinecraftForge.EVENT_BUS.addListener(FishLife::onJoin);
        MinecraftForge.EVENT_BUS.addListener(Feed::onJoin);
        MinecraftForge.EVENT_BUS.addListener(FishLife::onLeave);
        MinecraftForge.EVENT_BUS.addListener(FishLife::onLevelTick);
        MinecraftForge.EVENT_BUS.addListener(LifeCommand::onRegister);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            FishingClient.init(modBus);
        }
    }
}
