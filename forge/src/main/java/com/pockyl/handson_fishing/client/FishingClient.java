package com.pockyl.handson_fishing.client;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.journal.JournalBehavior;
import com.pockyl.handson_fishing.client.journal.ReaderLayer;
import com.pockyl.handson_fishing.client.journal.VrJournal;
import com.pockyl.handson_fishing.client.rod.RodModels;
import com.pockyl.handson_fishing.client.rod.SceneMotion;
import com.pockyl.handson_fishing.client.rod.TackleRenderer;
import com.pockyl.handson_fishing.client.station.RodBehavior;
import com.pockyl.handson_fishing.client.station.RodButton;
import com.pockyl.handson_fishing.client.stats.RodStatsPanel;
import com.pockyl.handson_fishing.client.tackle.SpoonStrike;
import com.pockyl.handson_fishing.client.tackle.TackleView;
import com.pockyl.handson_fishing.client.tackle.WaterCues;
import com.pockyl.handson_fishing.client.vr.HandCatch;
import com.pockyl.handson_fishing.client.vr.HandWords;
import com.pockyl.handson_fishing.client.vr.RodHandling;
import com.pockyl.handson_fishing.client.vr.RodLook;
import com.pockyl.handson_fishing.compat.CameraHook;
import com.pockyl.handson_fishing.registry.FishingEntities;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.registry.FishingParticles;
import com.pockyl.handson_fishing.tackle.TackleEntity;

/** Client setup: the rods' composed models, their colours, the tackle drawn the mod's way, the rod's held scene, and the tackle's stats in tooltips and beside the rod being built. */
public final class FishingClient {
    private FishingClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(RodModels::registerAdditional);
        modBus.addListener(RodModels::modifyBakingResult);
        modBus.addListener(RodModels::registerItemColors);
        modBus.addListener(FishingClient::registerRenderers);
        modBus.addListener(ReaderLayer::register);
        modBus.addListener(FishingClient::setup);
        modBus.addListener(FishingClient::registerParticles);
        // Last, so a fish another mod does not draw is never left tilted.
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, FishPose::onPre);
        MinecraftForge.EVENT_BUS.addListener(FishPose::onPost);
        MinecraftForge.EVENT_BUS.addListener(TackleView::onTick);
        if (CameraHook.wanted()) {
            // After the view, whose lift it reads.
            MinecraftForge.EVENT_BUS.addListener(CameraHook::onTick);
        }
        MinecraftForge.EVENT_BUS.addListener(RodHandling::onTick);
        MinecraftForge.EVENT_BUS.addListener(RodButton::onFrame);
        MinecraftForge.EVENT_BUS.addListener(RodButton::onTick);
        MinecraftForge.EVENT_BUS.addListener(SpoonStrike::onTick);
        MinecraftForge.EVENT_BUS.addListener(SpoonStrike::onMouse);
        MinecraftForge.EVENT_BUS.addListener(SpoonStrike::onKey);
        MinecraftForge.EVENT_BUS.addListener(SpoonStrike::onUse);
        TackleEntity.cues(WaterCues::onEvent);
        com.pockyl.handson_fishing.client.rod.Unhook.shareHands();
        MinecraftForge.EVENT_BUS.addListener(SceneMotion::onTick);
        modBus.addListener(TackleTooltips::registerFactories);
        MinecraftForge.EVENT_BUS.addListener(TackleTooltips::onTooltip);
        MinecraftForge.EVENT_BUS.addListener(TackleTooltips::onGather);
        MinecraftForge.EVENT_BUS.addListener(RodStatsPanel::onRender);
        MinecraftForge.EVENT_BUS.addListener(HandWords::onMessage);
        // Last, as FishPose: a renderer cancelled after the push would never pop it (Post is not fired then).
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, FishLook::onPre);
        MinecraftForge.EVENT_BUS.addListener(FishLook::onPost);
        MinecraftForge.EVENT_BUS.addListener(FishLook::onTooltip);
    }

    private static void setup(FMLClientSetupEvent event) {
        DiegesisClient.registerBehavior(HandsOnFishing.id("rod"), view -> new RodBehavior());
        // Before the rod's: a hand that points at the open journal is the journal's, unless it has a line to see to.
        VrJournal.register();
        WorldHands.register(HandsOnFishing.id("rod"), RodHandling.get());
        // Before the rod's: a hand with a catch in it holds nothing else.
        WorldHands.registerLook(HandsOnFishing.id("catch"), new HandCatch.Look());
        WorldHands.registerLook(HandsOnFishing.id("rod"), new RodLook());
        DiegesisClient.addBehavior(HandsOnFishing.id("journal"), view -> new JournalBehavior());
        // The journal being read is the open book in its reader's hands.
        event.enqueueWork(() -> ItemProperties.register(FishingItems.JOURNAL.get(), HandsOnFishing.id("open"),
                (stack, level, entity, seed) -> DiegesisClient.heldStation(stack).isPresent() ? 1.0F : 0.0F));
    }

    private static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(FishingParticles.RING.get(), RingParticle.Provider::new);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(FishingEntities.TACKLE.get(), TackleRenderer::new);
    }
}
