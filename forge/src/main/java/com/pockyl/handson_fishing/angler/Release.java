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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.registry.FishingParticles;

import java.util.Optional;

/**
 * Letting a fish go: Shift + use with a fish while looking at water within reach lowers it in, and it swims off alive (its own
 * entity, as the live fish of the lake are). A fish of three stars or more earns a little angler experience for it.
 */
public final class Release {
    /** How far the water may be, blocks. */
    private static final double REACH = 4.0D;
    /** The fewest stars a released fish needs to earn experience. */
    public static final int STARS_FOR_XP = 3;

    private Release() {
    }

    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack fish = event.getItemStack();
        if (!player.isSecondaryUseActive() || fish.isEmpty()) {
            return;
        }
        Optional<EntityType<?>> type = LiveFish.typeOf(fish.getItem());
        if (type.isEmpty()) {
            return;
        }
        Level level = event.getLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 to = eye.add(player.getLookAngle().scale(REACH));
        BlockHitResult hit = level.clip(new ClipContext(eye, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer angler)) {
            return;
        }
        Entity swimmer = type.get().create(server);
        if (swimmer == null) {
            return;
        }
        // Dressed, placed and readied before it joins the world, as a fish swimming in is: a stand-in of Starcatcher's would
        // otherwise pick a fish of its own on its first tick.
        Starcatcher.dress(swimmer, fish.getItem());
        Vec3 place = hit.getLocation().subtract(0.0D, 0.3D, 0.0D);
        swimmer.moveTo(place.x, place.y, place.z, player.getYRot(), 0.0F);
        if (swimmer instanceof Mob mob) {
            ForgeEventFactory.onFinalizeSpawn(mob, server, server.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.BUCKET, null, null);
        }
        if (!server.addFreshEntity(swimmer)) {
            return;
        }
        LiveFish.markLetGo(swimmer);
        int stars = Catches.stars(fish);
        boolean again = Catches.again(fish);
        // Read before the stack is used up: a weighed fish is a stack of one, empty (air) after the shrink.
        Item kind = fish.getItem();
        double weight = Catches.weight(fish);
        if (!player.getAbilities().instabuild) {
            fish.shrink(1);
        }
        Vec3 surface = hit.getLocation();
        server.sendParticles(FishingParticles.RING.get(), surface.x, surface.y, surface.z, 0, 0.7D, 0.0D, 0.0D, 1.0D);
        server.playSound(null, surface.x, surface.y, surface.z, SoundEvents.FISH_SWIM, SoundSource.PLAYERS, 0.6F, 1.0F);
        server.playSound(null, surface.x, surface.y, surface.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.25F, 1.4F);
        if (stars >= STARS_FOR_XP && !again) {
            int xp = AnglerProgress.of(angler).release(kind, stars, weight, angler.level().getGameTime());
            angler.displayClientMessage(Component.translatable("message." + HandsOnFishing.MOD_ID + ".released", swimmer.getName(), xp)
                    .withStyle(ChatFormatting.AQUA), true);
            AnglerNetwork.sync(angler);
        }
    }
}
