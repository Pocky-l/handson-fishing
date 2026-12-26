package com.pockyl.handson_fishing.client;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterConditionalItemModelPropertyEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import com.pockyl.diegesis.api.client.DiegesisClient;
import com.pockyl.diegesis.api.client.WorldHands;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.journal.BeingRead;
import com.pockyl.handson_fishing.client.journal.JournalBehavior;
import com.pockyl.handson_fishing.client.journal.JournalBody;
import com.pockyl.handson_fishing.client.journal.ReaderLayer;
import com.pockyl.handson_fishing.client.journal.VrJournal;
import com.pockyl.handson_fishing.client.rod.RodAssets;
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
import com.pockyl.handson_fishing.registry.FishingParticles;
import com.pockyl.handson_fishing.tackle.TackleEntity;

/** Client setup: the rods' composed models, their colours, the tackle drawn the mod's way, the rod's held scene, and the tackle's stats in tooltips and beside the rod being built. */
public final class FishingClient {
    private FishingClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(RodModels::registerStandalone);
        modBus.addListener(JournalBody::registerModels);
        // The journal being read is the open book in its reader's hands.
        modBus.addListener((RegisterConditionalItemModelPropertyEvent event) -> event.register(HandsOnFishing.id("being_read"), BeingRead.MAP_CODEC));
        // Before the first model load: the scene's ghosts are models of ours outside Diegesis' own folder.
        RodAssets.ghosts().forEach(DiegesisClient::registerModel);
        modBus.addListener(RodModels::modifyBakingResult);
        modBus.addListener(RodModels::bakingCompleted);
        modBus.addListener(RodModels::registerTintSources);
        modBus.addListener(com.pockyl.handson_fishing.client.rod.FishingRenderTypes::registerPipelines);
        // 1.21.11 line: what a fish's drawing needs of the fish, kept in its render state as it is made.
        modBus.addListener((net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent event) -> {
            event.<net.minecraft.world.entity.LivingEntity, net.minecraft.client.renderer.entity.state.LivingEntityRenderState>registerEntityModifier(
                    new com.google.common.reflect.TypeToken<net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?, ?>>() {
                    }, (entity, state) -> {
                        FishPose.extract(entity, state);
                        FishLook.extract(entity, state);
                        ReaderLayer.extract(entity, state);
                    });
            if (com.pockyl.handson_fishing.compat.Aquaculture.loaded()) {
                com.pockyl.handson_fishing.compat.aquaculture.AquaClient.registerRenderStateModifiers(event);
            }
        });
        modBus.addListener((net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) ->
                event.registerItem(com.pockyl.handson_fishing.client.rod.RodHands.EXTENSIONS, com.pockyl.handson_fishing.registry.FishingItems.ROD.get()));
        modBus.addListener(FishingClient::registerRenderers);
        modBus.addListener(ReaderLayer::register);
        modBus.addListener(FishingClient::setup);
        modBus.addListener(FishingClient::registerParticles);
        // Last, so a fish another mod does not draw is never left tilted.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FishPose::onPre);
        NeoForge.EVENT_BUS.addListener(FishPose::onPost);
        NeoForge.EVENT_BUS.addListener(TackleView::onTick);
        if (CameraHook.wanted()) {
            // After the view, whose lift it reads.
            NeoForge.EVENT_BUS.addListener(CameraHook::onTick);
        }
        NeoForge.EVENT_BUS.addListener(RodHandling::onTick);
        NeoForge.EVENT_BUS.addListener(RodButton::onFrame);
        NeoForge.EVENT_BUS.addListener(RodButton::onTick);
        NeoForge.EVENT_BUS.addListener(SpoonStrike::onTick);
        NeoForge.EVENT_BUS.addListener(SpoonStrike::onMouse);
        NeoForge.EVENT_BUS.addListener(SpoonStrike::onKey);
        NeoForge.EVENT_BUS.addListener(SpoonStrike::onUse);
        TackleEntity.cues(WaterCues::onEvent);
        NeoForge.EVENT_BUS.addListener(SceneMotion::onTick);
        modBus.addListener(TackleTooltips::registerFactories);
        NeoForge.EVENT_BUS.addListener(TackleTooltips::onTooltip);
        NeoForge.EVENT_BUS.addListener(TackleTooltips::onGather);
        NeoForge.EVENT_BUS.addListener(RodStatsPanel::onRender);
        NeoForge.EVENT_BUS.addListener(HandWords::onMessage);
        // Last, as FishPose: a renderer cancelled after the push would never pop it (Post is not fired then).
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FishLook::onPre);
        NeoForge.EVENT_BUS.addListener(FishLook::onPost);
        NeoForge.EVENT_BUS.addListener(FishLook::onTooltip);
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
    }

    private static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(FishingParticles.RING.get(), RingParticle.Provider::new);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(FishingEntities.TACKLE.get(), TackleRenderer::new);
    }
}
