package com.pockyl.handson_fishing.client.tackle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.client.vr.RodFeel;
import com.pockyl.handson_fishing.registry.FishingParticles;
import com.pockyl.handson_fishing.registry.FishingSounds;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.pockyl.handson_fishing.tackle.WaterSurface;

/**
 * Every particle and sound the fishing makes on the water and at the rod, in one place. A discrete cue (the float landing, a
 * nibble, the take, the strike, a fish gone, the lift) comes only from the tackle's event for it, so it plays once, when it
 * happens. A continuous one (the wake of a float drawn over the water, the drag's clicks, the creak of a straining rod, a tired
 * fish thrashing, water running off the catch) is spaced by the distance moved or by ticks, with a cap a second. Never vanilla's
 * fishing trail.
 */
public final class WaterCues {
    /** Blocks the float must be drawn over the water for one ring of its wake, and ticks at least between two. */
    private static final double WAKE_STEP = 0.6D;
    private static final int WAKE_GAP = 8;
    /** How far out to the sides the wake's pair is made (blocks, more the faster), and the chance a tick of a splash at 0.2 a tick. */
    private static final double WAKE_SPREAD = 0.08D;
    private static final float WAKE_SPLASH = 0.3F;
    /** Below this a tick the float is taken to lie still: no wake. */
    private static final double WAKE_FROM = 0.03D;
    /** A ring round the float starts outside it: blocks from its middle (the float is 3 pixels across). */
    private static final double FLOAT_HOLE = 0.14D;
    /** Ticks between drops from a hanging fish, and from junk (it pours); between a treasure's glints. */
    private static final int DRIP_FISH = 4;
    private static final int DRIP_JUNK = 2;
    private static final int GLINT = 6;
    /** Ticks between drops off the line while it is reeled in, and how far up the line from the float they fall, blocks. */
    private static final int DRIP_LINE = 3;
    private static final double LINE_DRIP_AT = 0.5D;
    /** Rain on the water by the float: the chance a tick of a small ring, and how far from the float it falls. */
    private static final float RAIN_CHANCE = 0.35F;
    private static final double RAIN_AROUND = 1.6D;

    /** Share of the splashes that pop as lava, and of bubbles and wake that smoke, on lava. */
    private static final float LAVA_POPS = 0.3F;
    private static final float LAVA_SMOKE = 0.4F;
    /** Share of the splashes that show as a wisp of cloud round a float hung in the air. */
    private static final float AIR_WISPS = 0.25F;
    /** A run across: ticks over which its spray builds up, and the tick its first swish is heard. */
    private static final float ACROSS_BUILD = 12.0F;
    private static final int ACROSS_SOUND = 4;
    /** Whether the cues being made are on lava: set where each cue starts (the client thread only). */
    private static boolean lava;
    /** Whether they are made in the air, round a cloud float hung there: no splashes, no drips, no rings. */
    private static boolean air;

    private WaterCues() {
    }

    /** The cue for an event of {@code tackle}: a state entered, or one within a state. */
    public static void onEvent(TackleEntity tackle, byte id) {
        if (!(tackle.level() instanceof ClientLevel level)) {
            return;
        }
        under(tackle);
        RodFeel.onEvent(tackle, id);
        RandomSource random = level.getRandom();
        if (id == TackleEntity.NIBBLE_EVENT) {
            int sensitivity = Math.max(0, tackle.stats().get(Stat.SENSITIVITY) - Stat.NEUTRAL);
            ring(tackle, 5 + sensitivity, 0.08D, 0.03D, ParticleTypes.SPLASH);
            ripple(tackle, 0.5D);
            sound(tackle.position(), FishingSounds.NIBBLE.get(), 1.0F, 0.9F + random.nextFloat() * 0.2F);
            return;
        }
        if (id == TackleEntity.SHAKE_EVENT) {
            // The fish shakes its head on the hook: the float jerks in a splash, the line thrums at the reel.
            TackleView.of(tackle).shook(tackle.tickCount);
            Entity live = tackle.fish();
            Vec3 at = live != null ? LiveFish.mouth(live, 1.0F) : tackle.position();
            double y = surface(level, at, at.y);
            boolean shallow = y - at.y < 1.0D;
            ring(tackle, shallow ? 8 : 4, 0.1D, 0.05D, shallow ? ParticleTypes.SPLASH : ParticleTypes.BUBBLE);
            ripple(tackle, 0.45D);
            sound(tackle.position(), SoundEvents.FISHING_BOBBER_SPLASH, shallow ? 0.35F : 0.2F, 0.7F + random.nextFloat() * 0.2F);
            if (shallow && tackle.size() > 0.0F) {
                sound(at, FishingSounds.THRASH.get(), 0.4F, 1.1F + random.nextFloat() * 0.2F);
            }
            Player holder = tackle.angler();
            if (holder != null) {
                sound(holder.getEyePosition(), FishingSounds.CREAK.get(), 0.5F, 1.2F + random.nextFloat() * 0.2F);
            }
            return;
        }
        if (id == TackleEntity.TORN_EVENT || id == TackleEntity.THROWN_EVENT) {
            // The fish is off: the line snaps back slack, the fish bolts in a swirl (a slack line: it leaps clear in a splash).
            TackleView.of(tackle).escaped();
            Entity live = tackle.fish();
            Vec3 at = live != null ? LiveFish.mouth(live, 1.0F) : tackle.position();
            double y = surface(level, at, at.y);
            int splashes = id == TackleEntity.THROWN_EVENT ? 14 : 6;
            for (int i = 0; i < splashes; i++) {
                particle(level, ParticleTypes.SPLASH, at.x + random.triangle(0.0D, 0.4D), y + 0.05D, at.z + random.triangle(0.0D, 0.4D),
                        0.0D, 0.08D, 0.0D);
            }
            ring(tackle, 10, 0.25D, 0.07D, ParticleTypes.SPLASH);
            ring(tackle, 8, 0.1D, 0.05D, ParticleTypes.BUBBLE);
            ripple(tackle, 0.8D);
            Player holder = tackle.angler();
            if (id == TackleEntity.TORN_EVENT && holder != null) {
                sound(holder.getEyePosition(), FishingSounds.SNAP.get(), 1.0F, 0.95F + random.nextFloat() * 0.1F);
            }
            if (live != null) {
                sound(at, FishingSounds.THRASH.get(), 0.6F, 1.0F + random.nextFloat() * 0.2F);
            }
            sound(tackle.position(), FishingSounds.LOST.get(), 1.0F, 0.85F + random.nextFloat() * 0.1F);
            return;
        }
        if (id == TackleEntity.TURNED_EVENT) {
            // Turned from its run across: it swirls round where its head came about.
            TackleView.of(tackle).turned();
            Entity live = tackle.fish();
            Vec3 at = live != null ? LiveFish.mouth(live, 1.0F) : tackle.position();
            ring(tackle, 12, 0.2D, 0.09D, ParticleTypes.SPLASH);
            ring(tackle, 6, 0.1D, 0.04D, ParticleTypes.BUBBLE);
            ripple(tackle, 0.9D);
            sound(tackle.position(), SoundEvents.FISHING_BOBBER_SPLASH, 0.5F, 0.8F + random.nextFloat() * 0.15F);
            if (live != null) {
                sound(at, FishingSounds.THRASH.get(), 0.5F, 1.0F + random.nextFloat() * 0.2F);
            }
            return;
        }
        if (id == TackleEntity.GONE_EVENT) {
            // The fish let go and swam off: a swirl where it was.
            ring(tackle, 10, 0.25D, 0.07D, ParticleTypes.SPLASH);
            ring(tackle, 6, 0.1D, 0.04D, ParticleTypes.BUBBLE);
            ripple(tackle, 0.6D);
            sound(tackle.position(), FishingSounds.LOST.get(), 0.8F, 1.1F + random.nextFloat() * 0.1F);
            return;
        }
        if (id < TackleEntity.STATE_EVENT) {
            return;
        }
        TackleState entered = TackleState.byId(id - TackleEntity.STATE_EVENT);
        Vec3 at = tackle.position();
        switch (entered) {
            case SETTLE -> {
                // The float drops in: a small splash and two rings, a pole's light float softer than a reel's cast.
                boolean pole = tackle.pole();
                ring(tackle, 6, 0.05D, 0.05D, ParticleTypes.SPLASH);
                ripple(tackle, pole ? 0.6D : 0.8D);
                ripple(tackle, 0.5D);
                sound(at, FishingSounds.LAND.get(), pole ? 0.75F : 1.0F, (pole ? 1.1F : 0.9F) + random.nextFloat() * 0.2F);
            }
            case SINK -> {
                // A bare hook slips in with a plip.
                ripple(tackle, 0.5D);
                sound(at, FishingSounds.LAND.get(), 0.45F, 1.35F + random.nextFloat() * 0.2F);
            }
            case SNAG -> {
                ring(tackle, 4, 0.06D, 0.02D, ParticleTypes.BUBBLE);
                ripple(tackle, 0.5D);
                sound(at, FishingSounds.SNAG.get(), 1.0F, 0.9F + random.nextFloat() * 0.2F);
            }
            case TAKE -> {
                ring(tackle, 6, 0.1D, 0.02D, ParticleTypes.BUBBLE);
                sound(at, SoundEvents.FISHING_BOBBER_SPLASH, 0.25F, 1.0F + (random.nextFloat() - random.nextFloat()) * 0.4F);
                sound(at, FishingSounds.TAKE.get(), 1.0F, 0.95F + random.nextFloat() * 0.1F);
                SoundEvent note = CatchRoll.hook(tackle.rod()).catchSound();
                if (note != null) {
                    // Aquaculture's note hook rings at the take.
                    sound(at, note, 1.0F, 1.0F);
                }
            }
            case FIGHT -> {
                // The strike: the line jerks tight, the water splashes round the float.
                ring(tackle, 12, 0.2D, 0.08D, ParticleTypes.SPLASH);
                ring(tackle, 8, 0.1D, 0.05D, ParticleTypes.BUBBLE);
                ripple(tackle, 1.0D);
                sound(at, FishingSounds.STRIKE.get(), 1.0F, 0.95F + random.nextFloat() * 0.1F);
                sound(at, SoundEvents.FISHING_BOBBER_SPLASH, 0.3F, 1.2F);
            }
            case LIFT -> lifted(tackle, level, random);
            case SPOON -> {
                if (surface(level, at, at.y) - at.y < 0.3D) {
                    // The spoon goes in: a heavier plop than a float's, and it is gone under.
                    ring(tackle, 5, 0.05D, 0.04D, ParticleTypes.SPLASH);
                    ripple(tackle, 0.6D);
                    sound(at, FishingSounds.LAND.get(), 0.9F, 0.7F + random.nextFloat() * 0.15F);
                }
            }
            case HIT -> {
                // A predator grabs the spoon: a hard knock up the line, the rod jerked down, a swirl over it.
                TackleView.of(tackle).shook(tackle.tickCount);
                ring(tackle, 6, 0.15D, 0.04D, ParticleTypes.BUBBLE);
                ripple(tackle, 0.5D);
                Player holder = tackle.angler();
                sound(holder != null ? holder.getEyePosition() : at, FishingSounds.HIT.get(), 1.0F, 0.95F + random.nextFloat() * 0.1F);
                sound(at, FishingSounds.TAKE.get(), 0.8F, 1.05F + random.nextFloat() * 0.1F);
            }
            default -> {
            }
        }
    }

    /** The catch leaves the water: the bigger, the bigger its splash, ring and sound. */
    private static void lifted(TackleEntity tackle, ClientLevel level, RandomSource random) {
        int power = tackle.fishWeight() > 0.0F ? CatchRoll.power(tackle.fishWeight()) : 1;
        Entity live = tackle.fish();
        Vec3 from = live != null ? LiveFish.mouth(live, 1.0F) : tackle.position();
        double surface = surface(level, from, from.y);
        double spread = 0.15D + 0.05D * power;
        for (int i = 0; i < 6 + 4 * power; i++) {
            particle(level, ParticleTypes.SPLASH, from.x + random.triangle(0.0D, spread), surface + 0.05D, from.z + random.triangle(0.0D,
                    spread), 0.0D, 0.1D, 0.0D);
        }
        particle(level, FishingParticles.RING.get(), from.x, surface, from.z, 0.6D + 0.25D * power, FLOAT_HOLE, 0.0D);
        sound(from, FishingSounds.LIFT.get(), 0.6F + 0.15F * power, 1.2F - 0.08F * power + random.nextFloat() * 0.2F);
    }

    /** The catch is taken off the hook: the hook's click, and a fish's last flop in the hand that takes it. */
    public static void unhooked(TackleEntity tackle) {
        under(tackle);
        RandomSource random = tackle.level().getRandom();
        sound(tackle.position(), FishingSounds.UNHOOK.get(), 1.0F, 0.95F + random.nextFloat() * 0.1F);
        if (tackle.fishWeight() > 0.0F) {
            sound(tackle.position(), FishingSounds.THRASH.get(), 0.35F, 1.25F + random.nextFloat() * 0.1F);
        }
    }

    /** Whether the catch is a fish (it beats its tail, drips along its body) rather than junk (it pours). */
    public static boolean fishy(TackleEntity tackle) {
        return tackle.fishWeight() > 0.0F || FishTraits.isFish(tackle.caught());
    }

    /** Treasure rather than junk: anything uncommon or enchanted, and Aquaculture's boxes and chests. */
    private static boolean treasure(ItemStack caught) {
        if (caught.getRarity() != Rarity.COMMON || caught.isEnchanted()) {
            return true;
        }
        String path = BuiltInRegistries.ITEM.getKey(caught.getItem()).getPath();
        return path.contains("treasure") || path.contains("box") || path.contains("bounty");
    }

    /** The cues that run on while a state lasts, once a client tick. */
    static void tick(TackleEntity tackle, TackleView view) {
        if (!(tackle.level() instanceof ClientLevel level)) {
            return;
        }
        under(tackle);
        RodFeel.tick(tackle, view);
        RandomSource random = level.getRandom();
        TackleState state = tackle.state();
        Player holder = tackle.angler();
        if (state == TackleState.WIND_UP && holder != null && Cast.charging(holder)
                && tackle.tickCount - tackle.baseWindUp() == Cast.CHARGE_FULL) {
            // Drawn back all the way: the rod creaks, the cast is fully charged.
            sound(holder.getEyePosition(), FishingSounds.CREAK.get(), 0.35F, 1.5F);
        }
        if (tackle.onWater() && state != TackleState.FIGHT && level.isRainingAt(tackle.blockPosition().above())
                && random.nextFloat() < RAIN_CHANCE) {
            // Rain on the water round the float.
            double x = tackle.getX() + (random.nextDouble() * 2.0D - 1.0D) * RAIN_AROUND;
            double z = tackle.getZ() + (random.nextDouble() * 2.0D - 1.0D) * RAIN_AROUND;
            double surface = WaterSurface.at(level, x, tackle.getY() + 0.2D, z);
            if (!Double.isNaN(surface)) {
                particle(level, FishingParticles.RING.get(), x, surface, z, 0.15D + random.nextDouble() * 0.15D, 0.0D, 0.0D);
            }
        }
        if (state == TackleState.LIFT && tackle.tickCount - view.hungTick <= 1 && !tackle.caught().isEmpty()) {
            hanging(tackle, view, level, random);
        }
        if (tackle.reeling() && (tackle.onWater() || state.fighting() || state.spoon()) && tackle.tickCount - view.lineTick <= 1
                && tackle.tickCount % DRIP_LINE == 0) {
            // Drops fall from the line where it comes up out of the water toward the rod.
            Vec3 toTip = view.lineTip.subtract(view.lineFrom);
            if (toTip.lengthSqr() >= 1.0D) {
                Vec3 out = view.lineFrom.add(toTip.normalize().scale(LINE_DRIP_AT + random.nextDouble() * 0.5D));
                particle(level, ParticleTypes.FALLING_WATER, out.x, out.y, out.z, 0.0D, 0.0D, 0.0D);
            }
        }
        double moved = Math.sqrt(Mth.square(tackle.getX() - tackle.xo) + Mth.square(tackle.getZ() - tackle.zo));
        if (tackle.onWater() && state != TackleState.LIFT && moved > WAKE_FROM) {
            // Drawn over the water, by the reel or a fish, the float leaves vanilla's fishing wake behind it, a splash now and
            // then, and a ring each stretch.
            wake(tackle, level, random, moved);
            view.wakeTravel += moved;
            if (view.wakeTravel >= WAKE_STEP && tackle.tickCount - view.lastWake >= WAKE_GAP) {
                ripple(tackle, Math.min(0.7D, 0.5D + moved));
                view.wakeTravel = 0.0D;
                view.lastWake = tackle.tickCount;
            }
        }
        if (state == TackleState.FIGHT && tackle.fish() == null && !tackle.caught().isEmpty() && !fishy(tackle)) {
            junk(tackle, level, random, moved);
        }
        Player angler = holder;
        if (!state.fighting() || angler == null) {
            view.wasLocked = false;
            view.wasRunning = false;
            view.wasSide = 0;
            return;
        }
        Vec3 reel = new Vec3(angler.getX(), angler.getEyeY(), angler.getZ());
        boolean locked = tackle.locked();
        if (state == TackleState.FIGHT && locked != view.wasLocked) {
            // The two moments to read: the line comes to its top (stop), and it has eased (reel again).
            sound(reel, locked ? FishingSounds.STRAIN.get() : FishingSounds.READY.get(), 1.0F, 0.95F + random.nextFloat() * 0.1F);
            RodFeel.rod(tackle, locked ? HandFeel.KNOCK : HandFeel.TICK, locked ? 0.5F : 0.8F);
        }
        view.wasLocked = locked;
        boolean running = tackle.running();
        if (state == TackleState.FIGHT && running && !view.wasRunning) {
            // A run begins: the water boils where the fish turns and bolts, and the float is snatched away.
            ring(tackle, 10, 0.2D, 0.08D, ParticleTypes.SPLASH);
            ring(tackle, 6, 0.1D, 0.04D, ParticleTypes.BUBBLE);
            ripple(tackle, 0.7D);
            sound(tackle.position(), SoundEvents.FISHING_BOBBER_SPLASH, 0.45F, 0.6F + random.nextFloat() * 0.15F);
        }
        view.wasRunning = running;
        int side = state == TackleState.FIGHT ? tackle.sidePull() : 0;
        view.sideAge = side == 0 ? 0 : side == view.wasSide ? view.sideAge + 1 : 1;
        if (side != 0) {
            float progress = tackle.sideProgress();
            across(tackle, level, random, side, view.sideAge, progress);
            if (progress > view.sideProgress + 0.004F && tackle.tickCount % 3 == 0) {
                // Swept against it, the rod loads: its creak rises as the fish comes round.
                sound(reel, FishingSounds.CREAK.get(), 0.35F + 0.4F * progress, 0.8F + 0.7F * progress);
                RodFeel.rod(tackle, HandFeel.BUMP, 0.3F + 0.4F * progress);
            }
            view.sideProgress = progress;
        } else {
            view.sideProgress = 0.0F;
        }
        view.wasSide = side;
        if (state == TackleState.FIGHT && tackle.tearing() && tackle.tickCount % 3 == 0) {
            // Forced too long at its top, the line sings: the hook is near tearing out.
            sound(reel, FishingSounds.SING.get(), 1.0F, 0.95F + random.nextFloat() * 0.1F);
        }
        if (state == TackleState.FIGHT && tackle.slipping() && !tackle.pole() && tackle.tickCount % 2 == 0) {
            // The drag gives line: quick ratchet clicks at the reel.
            sound(reel.subtract(0.0D, 0.4D, 0.0D), FishingSounds.DRAG.get(), 1.0F, 0.9F + random.nextFloat() * 0.15F);
            RodFeel.rod(tackle, HandFeel.CLICK, 0.35F);
        }
        if (state == TackleState.FIGHT && tackle.surfaced() && tackle.tickCount % (5 + random.nextInt(5)) == 0) {
            Entity live = tackle.fish();
            Vec3 at = live != null ? LiveFish.mouth(live, 1.0F) : tackle.position();
            double y = surface(level, at, at.y);
            for (int i = 0; i < 6; i++) {
                particle(level, ParticleTypes.SPLASH, at.x + random.triangle(0.0D, 0.3D), y + 0.05D, at.z + random.triangle(0.0D, 0.3D),
                        0.0D, 0.05D, 0.0D);
            }
            boolean fishy = FishTraits.isFish(tackle.caught()) || tackle.size() > 0.0F;
            sound(at, fishy ? FishingSounds.THRASH.get() : SoundEvents.GENERIC_SPLASH, fishy ? 1.0F : 0.15F, 0.9F + random.nextFloat() * 0.2F);
        }
        if (state == TackleState.LIFT && (view.liftAge() <= Catch.liftTicks(tackle.pole()) || tackle.tickCount % 4 == 0)) {
            // Water runs off the catch as it comes out, then drips while it hangs: one that waits for a tracked hand from where it is drawn.
            Vec3 from = tackle.waits() ? view.hungAt : tackle.position();
            particle(level, ParticleTypes.FALLING_WATER, from.x + random.triangle(0.0D, 0.15D), from.y - 0.2D,
                    from.z + random.triangle(0.0D, 0.15D), 0.0D, 0.0D, 0.0D);
        }
        float tension = view.tension(1.0F);
        if (tension > 0.45F) {
            int every = tension > 0.85F ? 3 : tension > 0.65F ? 6 : 10;
            if (tackle.tickCount % every == 0) {
                float load = (tension - 0.45F) / 0.55F;
                sound(reel, FishingSounds.CREAK.get(), 0.4F + 0.6F * load, 0.7F + 0.8F * tension);
                RodFeel.rod(tackle, HandFeel.BUMP, 0.35F + 0.65F * load);
            }
        }
    }

    /**
     * The fish runs across the line: the line cuts through the water at the float, throwing spray ahead of it and swishing; it
     * builds up over the first {@link #ACROSS_BUILD} ticks and dies down as the angler's sweep turns the fish.
     */
    private static void across(TackleEntity tackle, ClientLevel level, RandomSource random, int side, int age, float progress) {
        Player angler = tackle.angler();
        if (angler == null) {
            return;
        }
        double tx = angler.getX() - tackle.getX();
        double tz = angler.getZ() - tackle.getZ();
        double length = Math.sqrt(tx * tx + tz * tz);
        if (length < 1.0E-3D) {
            return;
        }
        tx /= length;
        tz /= length;
        // The way it goes round the angler, as the server swims it.
        double wayX = tz * side;
        double wayZ = -tx * side;
        double surface = surface(level, tackle.position(), tackle.getY());
        float strength = Math.min(1.0F, age / ACROSS_BUILD) * (1.0F - 0.8F * progress);
        float drops = strength * 3.0F;
        int count = (int) drops + (random.nextFloat() < drops - (int) drops ? 1 : 0);
        for (int i = 0; i < count; i++) {
            // A splash given a level speed is thrown up by vanilla at its own pace, off along that speed.
            double speed = (0.05D + random.nextDouble() * 0.07D) * (0.5D + 0.5D * strength);
            double spread = random.triangle(0.0D, 0.6D);
            double dx = (wayX + -wayZ * spread) * speed;
            double dz = (wayZ + wayX * spread) * speed;
            particle(level, ParticleTypes.SPLASH, tackle.getX() + wayX * 0.12D, surface + 0.03D, tackle.getZ() + wayZ * 0.12D, dx, 0.0D, dz);
        }
        if (random.nextFloat() < strength * 0.5F) {
            // The line's own furrow: a fishing wake left along the line toward the rod.
            double back = 0.3D + random.nextDouble() * 0.6D;
            particle(level, ParticleTypes.FISHING, tackle.getX() + tx * back, Math.floor(surface - 0.01D) + 1.0D, tackle.getZ() + tz * back,
                    0.0D, 0.0D, 0.0D);
        }
        if (age == ACROSS_SOUND || age > ACROSS_SOUND && tackle.tickCount % 6 == 0 && random.nextFloat() < strength) {
            sound(tackle.position(), SoundEvents.GENERIC_SWIM, 0.15F + 0.2F * strength, 1.4F + random.nextFloat() * 0.3F);
        }
    }

    /**
     * Junk on the hook: bubbles rise from the float as it is drawn under, and the bottom it is dragged along clouds up in puffs of
     * its own block.
     */
    private static void junk(TackleEntity tackle, ClientLevel level, RandomSource random, double moved) {
        double surface = surface(level, tackle.position(), tackle.getY());
        if (tackle.getY() < surface - 0.25D && tackle.tickCount % 4 == 0) {
            particle(level, ParticleTypes.BUBBLE, tackle.getX() + random.triangle(0.0D, 0.1D), tackle.getY() + 0.1D,
                    tackle.getZ() + random.triangle(0.0D, 0.1D), 0.0D, 0.04D, 0.0D);
        }
        if (moved < 0.02D || tackle.tickCount % 3 != 0) {
            return;
        }
        double floor = WaterSurface.floor(level, tackle.position().add(0.0D, 0.05D, 0.0D));
        BlockPos below = BlockPos.containing(tackle.getX(), floor - 0.5D, tackle.getZ());
        BlockState bed = level.getBlockState(below);
        if (bed.isAir() || bed.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            particle(level, new BlockParticleOption(ParticleTypes.BLOCK, bed), tackle.getX() + random.triangle(0.0D, 0.25D), floor + 0.05D,
                    tackle.getZ() + random.triangle(0.0D, 0.25D), 0.0D, 0.0D, 0.0D);
        }
    }

    /** Water drips from the catch while it hangs (a boot pours), and a few glints round a treasure. */
    private static void hanging(TackleEntity tackle, TackleView view, ClientLevel level, RandomSource random) {
        boolean fish = fishy(tackle);
        Vec3 hook = view.hungAt;
        if (tackle.tickCount % (fish ? DRIP_FISH : DRIP_JUNK) == 0) {
            double along = fish ? view.hungLength * (0.4D + 0.5D * random.nextDouble()) : 0.2D;
            double spread = fish ? 0.05D : 0.12D;
            particle(level, ParticleTypes.FALLING_WATER, hook.x + view.hangDown.x * along + (random.nextDouble() - 0.5D) * spread,
                    hook.y + view.hangDown.y * along, hook.z + view.hangDown.z * along + (random.nextDouble() - 0.5D) * spread, 0.0D, 0.0D,
                    0.0D);
        }
        if (treasure(tackle.caught()) && tackle.tickCount % GLINT == 0) {
            particle(level, ParticleTypes.WAX_ON, hook.x + (random.nextDouble() - 0.5D) * 0.4D, hook.y - 0.2D + random.nextDouble() * 0.3D,
                    hook.z + (random.nextDouble() - 0.5D) * 0.4D, 0.0D, 0.02D, 0.0D);
        }
    }

    /**
     * One tick of the wake behind a float drawn {@code moved} blocks over the water, of vanilla's own particles: the fishing wake
     * a fish leaves, one to each side behind it, and now and then a splash where it cuts the water.
     */
    private static void wake(TackleEntity tackle, ClientLevel level, RandomSource random, double moved) {
        double wayX = (tackle.getX() - tackle.xo) / moved;
        double wayZ = (tackle.getZ() - tackle.zo) / moved;
        double surface = surface(level, tackle.position(), tackle.getY());
        // At the top of the water's block, where vanilla's own fishing wake is made (lower, it is taken off at once).
        double y = Math.floor(surface - 0.01D) + 1.0D;
        double spread = WAKE_SPREAD + Math.min(moved, 0.35D);
        for (int side = -1; side <= 1; side += 2) {
            double outX = -wayZ * side;
            double outZ = wayX * side;
            double back = 0.1D + random.nextDouble() * moved;
            double out = spread * (0.5D + random.nextDouble() * 0.5D);
            particle(level, ParticleTypes.FISHING, tackle.getX() - wayX * back + outX * out, y, tackle.getZ() - wayZ * back + outZ * out,
                    0.0D, 0.0D, 0.0D);
        }
        if (random.nextFloat() < WAKE_SPLASH * Math.min(moved, 0.35D) / 0.2D) {
            particle(level, ParticleTypes.SPLASH, tackle.getX() + wayX * 0.08D, surface + 0.05D, tackle.getZ() + wayZ * 0.08D, 0.0D,
                    0.0D, 0.0D);
        }
    }

    /** A ring of particles on the water around the float, spreading out. */
    private static void ring(TackleEntity tackle, int count, double radius, double speed, ParticleOptions particle) {
        ClientLevel level = (ClientLevel) tackle.level();
        double y = surface(level, tackle.position(), tackle.getY());
        float start = level.getRandom().nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < count; i++) {
            float angle = start + Mth.TWO_PI * i / count;
            double x = Mth.cos(angle);
            double z = Mth.sin(angle);
            particle(level, particle, tackle.getX() + x * radius, y + 0.02D, tackle.getZ() + z * radius, x * speed, 0.01D, z * speed);
        }
    }

    /** One of our flat rings on the water at the float, {@code size} blocks across when spread. */
    private static void ripple(TackleEntity tackle, double size) {
        ClientLevel level = (ClientLevel) tackle.level();
        particle(level, FishingParticles.RING.get(), tackle.getX(), surface(level, tackle.position(), tackle.getY()), tackle.getZ(), size, FLOAT_HOLE,
                0.0D);
    }

    private static double surface(ClientLevel level, Vec3 at, double otherwise) {
        double surface = WaterSurface.at(level, at.add(0.0D, 0.2D, 0.0D));
        return Double.isNaN(surface) ? otherwise : surface;
    }

    private static void sound(Vec3 at, SoundEvent sound, float volume, float pitch) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            SoundEvent heard = lava ? lavaSound(sound) : sound;
            if (air && lavaSound(sound) != sound) {
                // What would splash is silent in the air.
                return;
            }
            level.playLocalSound(at.x, at.y, at.z, heard, SoundSource.NEUTRAL, volume, pitch, false);
        }
    }

    /**
     * A particle of the cues, put as it is on water; on lava the lava's own instead ({@code lava-fishing.md}): its pops for the
     * splashes (fewer), smoke for the bubbles and the wake, falling lava for the drips, no water rings.
     */
    private static void particle(ClientLevel level, ParticleOptions type, double x, double y, double z, double dx, double dy, double dz) {
        if (air) {
            // In the air nothing splashes, bubbles or drips: a wisp of cloud now and then where water would fly.
            if (type == ParticleTypes.SPLASH && level.getRandom().nextFloat() < AIR_WISPS) {
                level.addParticle(ParticleTypes.CLOUD, x, y, z, dx * 0.1D, 0.01D, dz * 0.1D);
            }
            return;
        }
        if (!lava) {
            level.addParticle(type, x, y, z, dx, dy, dz);
            return;
        }
        RandomSource random = level.getRandom();
        if (type == ParticleTypes.SPLASH) {
            if (random.nextFloat() < LAVA_POPS) {
                level.addParticle(ParticleTypes.LAVA, x, y, z, 0.0D, 0.0D, 0.0D);
            }
        } else if (type == ParticleTypes.BUBBLE || type == ParticleTypes.FISHING) {
            if (random.nextFloat() < LAVA_SMOKE) {
                level.addParticle(ParticleTypes.SMOKE, x, y + 0.05D, z, 0.0D, 0.03D, 0.0D);
            }
        } else if (type == ParticleTypes.FALLING_WATER) {
            level.addParticle(ParticleTypes.FALLING_LAVA, x, y, z, 0.0D, 0.0D, 0.0D);
        } else if (type.getType() != FishingParticles.RING.get()) {
            level.addParticle(type, x, y, z, dx, dy, dz);
        }
    }

    /** Reads what the cues of {@code tackle} are made on: lava, or the air round a cloud float hung there. */
    private static void under(TackleEntity tackle) {
        air = tackle.aloft();
        lava = !air && lavaUnder(tackle.level(), tackle.position());
    }

    /** What lava makes of a splash: a pop. */
    private static SoundEvent lavaSound(SoundEvent sound) {
        if (sound == SoundEvents.FISHING_BOBBER_SPLASH || sound == SoundEvents.GENERIC_SPLASH || sound == FishingSounds.LAND.get()
                || sound == FishingSounds.LIFT.get() || sound == FishingSounds.THRASH.get()) {
            return SoundEvents.LAVA_POP;
        }
        return sound;
    }

    /** Whether the first liquid at or under {@code at} (a few blocks down: a fish lifted out of it) is lava. */
    private static boolean lavaUnder(net.minecraft.world.level.Level level, Vec3 at) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
        for (int i = 0; i < 4; i++, pos.move(0, -1, 0)) {
            if (!level.getFluidState(pos).isEmpty()) {
                return WaterSurface.lava(level, pos);
            }
        }
        return false;
    }
}
