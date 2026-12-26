package com.pockyl.handson_fishing.angler;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.registry.FishingParticles;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Letting a fish go: Shift + use with a fish while looking at water within reach lowers it in, and it swims off alive (its own
 * entity, as the live fish of the lake are). A fish of three stars or more earns a little angler experience for it. A tracked hand
 * (VR) that took a catch off the hook lets it go by opening over the water.
 */
public final class Release {
    /** How far the water may be, blocks. */
    private static final double REACH = 4.0D;
    /** The fewest stars a released fish needs to earn experience. */
    public static final int STARS_FOR_XP = 3;
    /** Ticks a catch taken off the hook by hand may be let go from that hand: half a minute. */
    public static final int IN_HAND = 600;
    private static final Map<Player, Held> HELD = Collections.synchronizedMap(new WeakHashMap<>());

    /** How far under the eyes a hand held out over the water is thought to be: from there down it must be clear, blocks. */
    private static final double HAND_UNDER = 0.4D;

    /**
     * A catch just landed that its angler's tracked hand still holds, until this game time: in the inventory, or at the feet when that
     * was full, as the entity of id {@code lying} (else -1; the entity itself would keep its level, and so the angler, in memory).
     */
    private record Held(ItemStack fish, long until, int lying) {
    }

    private Release() {
    }

    /**
     * {@code fish} was taken off the hook by {@code angler}'s tracked hand and went into their inventory, or {@code lying} at their feet
     * when that was full.
     */
    public static void inHand(ServerPlayer angler, ItemStack fish, @Nullable ItemEntity lying) {
        if (LiveFish.typeOf(fish.getItem()).isPresent()) {
            HELD.put(angler, new Held(fish.copyWithCount(1), angler.level().getGameTime() + IN_HAND, lying == null ? -1 : lying.getId()));
        } else {
            HELD.remove(angler);
        }
    }

    /** A catch was landed that no hand holds: one landed before it can be let go no more, or the hand would let go of the wrong fish. */
    public static void notInHand(Player angler) {
        HELD.remove(angler);
    }

    /**
     * The hand let the catch fall into the water {@code offset} from the angler's eyes: the very catch it took off the hook leaves
     * the inventory and swims off. Once a catch, whatever comes of it; nothing when it is no longer theirs, or no water is in
     * reach there ({@link #spot}).
     */
    public static boolean letGo(ServerPlayer angler, Vec3 offset) {
        Held held = HELD.remove(angler);
        if (held == null || angler.level().getGameTime() > held.until || !angler.isAlive() || angler.isSpectator()) {
            return false;
        }
        Vec3 spot = spot(angler.level(), angler, offset);
        if (spot == null) {
            return false;
        }
        ItemStack fish = find(angler, held.fish);
        if (!fish.isEmpty()) {
            return release(angler.serverLevel(), angler, fish, spot, true);
        }
        if (held.lying < 0 || !(angler.level().getEntity(held.lying) instanceof ItemEntity lying) || lying.isRemoved()
                || !ItemStack.isSameItemSameComponents(lying.getItem(), held.fish)) {
            return false;
        }
        ItemStack left = lying.getItem().copy();
        if (!release(angler.serverLevel(), angler, left, spot, true)) {
            return false;
        }
        if (left.isEmpty()) {
            lying.discard();
        } else {
            lying.setItem(left);
        }
        return true;
    }

    /**
     * Where a fish let fall into the water {@code offset} from {@code player}'s eyes goes in, or null when they cannot let one go
     * there: no water, or not in reach ({@link #REACH}, as a use has it). Seen from the eyes, on along the sight line to the end of
     * the reach, as the point named may lie a hair above the water; or right under a hand held out over it, past the edge of the
     * jetty the angler stands on. The client asks the same before it lets the fish fall.
     */
    @Nullable
    public static Vec3 spot(Level level, Player player, Vec3 offset) {
        // Not "greater than": a number that is none is out of reach as well.
        if (!(offset.lengthSqr() <= REACH * REACH) || offset.lengthSqr() < 1.0E-6D) {
            return null;
        }
        BlockHitResult seen = water(level, player, offset.normalize());
        if (seen != null) {
            return seen.getLocation();
        }
        Vec3 eyes = player.getEyePosition();
        Vec3 named = eyes.add(offset);
        Vec3 hand = new Vec3(named.x, eyes.y - HAND_UNDER, named.z);
        if (hand.y <= named.y || level.clip(new ClipContext(eyes, hand, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType()
                != HitResult.Type.MISS) {
            return null;
        }
        BlockHitResult under = water(level, player, hand, named.subtract(0.0D, 0.2D, 0.0D));
        return under == null ? null : under.getLocation();
    }

    /** Whether letting {@code fish} go earns experience: of enough stars, and never let go before. */
    public static boolean pays(ItemStack fish) {
        return Catches.stars(fish) >= STARS_FOR_XP && !Catches.again(fish);
    }

    private static ItemStack find(Player angler, ItemStack like) {
        for (int slot = 0; slot < angler.getInventory().getContainerSize(); slot++) {
            ItemStack stack = angler.getInventory().getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, like)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** Where {@code player}'s sight along {@code way} meets water within reach, nothing before it; else null. */
    @Nullable
    private static BlockHitResult water(Level level, Player player, Vec3 way) {
        Vec3 eye = player.getEyePosition();
        return water(level, player, eye, eye.add(way.scale(REACH)));
    }

    /** Where the way {@code from} one point {@code to} another meets water, nothing before it; else null. */
    @Nullable
    private static BlockHitResult water(Level level, Player player, Vec3 from, Vec3 to) {
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
        return hit.getType() == HitResult.Type.BLOCK && level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER) ? hit : null;
    }

    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack fish = event.getItemStack();
        if (!player.isSecondaryUseActive() || fish.isEmpty()) {
            return;
        }
        if (LiveFish.typeOf(fish.getItem()).isEmpty()) {
            return;
        }
        Level level = event.getLevel();
        BlockHitResult hit = water(level, player, player.getLookAngle());
        if (hit == null) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level instanceof ServerLevel server && player instanceof ServerPlayer angler) {
            release(server, angler, fish, hit.getLocation(), !angler.getAbilities().instabuild);
        }
    }

    /** One of the stack {@code fish} swims off at {@code surface}; {@code takes}: it leaves the stack. */
    private static boolean release(ServerLevel server, ServerPlayer angler, ItemStack fish, Vec3 surface, boolean takes) {
        Optional<EntityType<?>> type = LiveFish.typeOf(fish.getItem());
        Entity swimmer = type.isEmpty() ? null : type.get().create(server);
        if (swimmer == null) {
            return false;
        }
        // Dressed, placed and readied before it joins the world, as a fish swimming in is: a stand-in of Starcatcher's would
        // otherwise pick a fish of its own on its first tick.
        Starcatcher.dress(swimmer, fish.getItem());
        Vec3 place = surface.subtract(0.0D, 0.3D, 0.0D);
        swimmer.moveTo(place.x, place.y, place.z, angler.getYRot(), 0.0F);
        if (swimmer instanceof Mob mob) {
            EventHooks.finalizeMobSpawn(mob, server, server.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.BUCKET, null);
        }
        if (!server.addFreshEntity(swimmer)) {
            return false;
        }
        LiveFish.markLetGo(swimmer);
        int stars = Catches.stars(fish);
        boolean again = Catches.again(fish);
        boolean pays = pays(fish);
        // Read before the stack is used up: a weighed fish is a stack of one, empty (air) after the shrink.
        Item kind = fish.getItem();
        Component name = FishGuide.name(fish);
        double weight = Catches.weight(fish);
        if (takes) {
            fish.shrink(1);
        } else if (pays) {
            // Creative keeps the fish in hand: it pays once.
            Catches.markAgain(fish);
        }
        server.sendParticles(FishingParticles.RING.get(), surface.x, surface.y, surface.z, 0, 0.7D, 0.0D, 0.0D, 1.0D);
        server.playSound(null, surface.x, surface.y, surface.z, SoundEvents.FISH_SWIM, SoundSource.PLAYERS, 0.6F, 1.0F);
        server.playSound(null, surface.x, surface.y, surface.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.25F, 1.4F);
        String message = "message." + HandsOnFishing.MOD_ID + ".released";
        if (pays) {
            AnglerProgress progress = AnglerProgress.of(angler);
            int levelBefore = progress.level();
            int xpBefore = progress.xp();
            int xp = progress.release(kind, stars, weight, angler.level().getGameTime());
            Hints.message(angler, Component.translatable(message, name, xp).withStyle(ChatFormatting.AQUA), 0);
            LevelNews.tell(angler, levelBefore, xpBefore);
            AnglerNetwork.sync(angler);
        } else {
            // Said too when it pays nothing, and why: too small, or paid before.
            Hints.message(angler, Component.translatable(message + (again ? ".again" : ".small"), name, STARS_FOR_XP), 0);
        }
        return true;
    }
}
