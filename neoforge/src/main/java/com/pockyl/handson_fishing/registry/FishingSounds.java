package com.pockyl.handson_fishing.registry;

import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;

import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * The fishing's cues, each with its own subtitle. All of them are vanilla's or Aquaculture's sounds, quieter and pitched
 * ({@code assets/handson_fishing/sounds.json}).
 */
public final class FishingSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, HandsOnFishing.MOD_ID);

    /** The float drops into the water. */
    public static final DeferredHolder<SoundEvent, SoundEvent> LAND = sound("fishing.land");
    /** A fish tries the bait: the float twitches. */
    public static final DeferredHolder<SoundEvent, SoundEvent> NIBBLE = sound("fishing.nibble");
    /** The fish takes: the line tightens. */
    public static final DeferredHolder<SoundEvent, SoundEvent> TAKE = sound("fishing.take");
    public static final DeferredHolder<SoundEvent, SoundEvent> SNAG = sound("fishing.snag");
    public static final DeferredHolder<SoundEvent, SoundEvent> BAIT = sound("fishing.bait");
    /** The rod jerks up and sets the hook. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STRIKE = sound("fishing.strike");
    /** The reel's drag gives line to a running fish. */
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAG = sound("fishing.drag");
    /** The rod under load. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CREAK = sound("fishing.creak");
    /** A tired fish beats the surface. */
    public static final DeferredHolder<SoundEvent, SoundEvent> THRASH = sound("fishing.thrash");
    /** The hook comes free and the line goes slack. */
    public static final DeferredHolder<SoundEvent, SoundEvent> LOST = sound("fishing.lost");
    public static final DeferredHolder<SoundEvent, SoundEvent> SNAP = sound("fishing.snap");
    public static final DeferredHolder<SoundEvent, SoundEvent> SING = sound("fishing.sing");
    /** The catch comes out of the water. */
    public static final DeferredHolder<SoundEvent, SoundEvent> LIFT = sound("fishing.lift");
    /** The line comes to its top: stop reeling. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STRAIN = sound("fishing.strain");
    /** The line has eased: the reel bites again. */
    public static final DeferredHolder<SoundEvent, SoundEvent> READY = sound("fishing.ready");
    /** The catch is taken off the hook. */
    public static final DeferredHolder<SoundEvent, SoundEvent> UNHOOK = sound("fishing.unhook");
    /** A large or massive fish is landed. */
    public static final DeferredHolder<SoundEvent, SoundEvent> TROPHY = sound("fishing.trophy");
    /** A predator grabs the spoon: a hard knock up the line into the rod. */
    public static final DeferredHolder<SoundEvent, SoundEvent> HIT = sound("fishing.hit");

    private FishingSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(HandsOnFishing.id(name)));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
