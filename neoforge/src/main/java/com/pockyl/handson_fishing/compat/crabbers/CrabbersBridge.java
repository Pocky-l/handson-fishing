package com.pockyl.handson_fishing.compat.crabbers;

import alabaster.crabbersdelight.common.Config;
import alabaster.crabbersdelight.common.block.entity.inventory.TackleBoxItemHandler;
import alabaster.crabbersdelight.common.fishingspot.FishingSpotManager;
import alabaster.crabbersdelight.common.item.LureItem;
import alabaster.crabbersdelight.common.item.fishing.LureEffect;
import alabaster.crabbersdelight.common.utils.TackleBoxProximity;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.CrabbersDelight;
import com.pockyl.handson_fishing.tackle.TackleEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Crabber's Delight's own calls, behind {@link CrabbersDelight}: the only class that touches the mod. The tackle box is found as
 * it finds it (held, in the hotbar, or placed within three blocks), and every value is its own, as its events give them to a
 * vanilla hook.
 */
public final class CrabbersBridge {
    /** Its fishing line in the box: a cast flies half again as fast. */
    private static final double LINE_CAST = 1.5D;
    /** Its barbed lure: a bite stays at least this many ticks. */
    private static final int BARBED_TAKE = 60;
    /** Its fishing spots: the luck in one, and the longest wait for a bite there. */
    private static final float SPOT_LUCK = 6.0F;
    private static final int SPOT_WAIT = 60;
    /** Its advancement for fishing with bait or a lure. */
    private static final ResourceLocation MASTER_BAITER = ResourceLocation.fromNamespaceAndPath(CrabbersDelight.MOD_ID, "main/master_baiter");

    private CrabbersBridge() {
    }

    public static double castScale(Player angler) {
        TackleBoxProximity.TackleBoxAccess box = TackleBoxProximity.find(angler);
        return box != null && !box.getSlot(TackleBoxItemHandler.LINE_SLOT).isEmpty() ? LINE_CAST : 1.0D;
    }

    public static boolean doubles(Player angler) {
        return lure(angler) == LureEffect.DOUBLE;
    }

    public static int takeAtLeast(Player angler) {
        return lure(angler) == LureEffect.BARBED ? BARBED_TAKE : 0;
    }

    public static float spotLuck(TackleEntity tackle) {
        if (inSpot(tackle)) {
            return SPOT_LUCK;
        }
        try {
            return Config.OUTSIDE_FISHING_SPOT_LUCK_PENALTY_ENABLED.get()
                    ? -Config.OUTSIDE_FISHING_SPOT_LUCK_PENALTY_AMOUNT.get().floatValue() : 0.0F;
        } catch (IllegalStateException notLoaded) {
            // Its settings are not read yet: no penalty.
            return 0.0F;
        }
    }

    public static int waitCap(TackleEntity tackle) {
        return inSpot(tackle) ? SPOT_WAIT : Integer.MAX_VALUE;
    }

    public static void waiting(TackleEntity tackle) {
        if (inSpot(tackle) && tackle.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.WAX_OFF, tackle.getX(), tackle.getY() + 0.5D, tackle.getZ(), 8, 0.3D, 0.3D, 0.3D, 0.0D);
        }
    }

    @Nullable
    public static List<ItemStack> baitRoll(TackleEntity tackle, ServerLevel level, Player angler) {
        Bait bait = bait(angler, level);
        if (bait == null) {
            return null;
        }
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, tackle.position())
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .withOptionalParameter(LootContextParams.THIS_ENTITY, angler)
                .create(LootContextParamSets.FISHING);
        return new ArrayList<>(bait.table().getRandomItems(params));
    }

    public static void landed(Player angler) {
        TackleBoxProximity.TackleBoxAccess box = TackleBoxProximity.find(angler);
        if (box == null) {
            return;
        }
        boolean earned = !box.getSlot(TackleBoxItemHandler.LURE_SLOT).isEmpty();
        if (lure(angler) != LureEffect.AUTOMATIC) {
            // Its automatic lure does nothing on this rod, so it does not wear either.
            wear(box, TackleBoxItemHandler.LURE_SLOT, angler);
        }
        wear(box, TackleBoxItemHandler.LINE_SLOT, angler);
        Bait bait = angler.level() instanceof ServerLevel level ? bait(angler, level) : null;
        if (bait != null) {
            ItemStack used = box.getSlot(bait.slot()).copy();
            used.shrink(1);
            box.setSlot(bait.slot(), used);
            earned = true;
        }
        if (earned && angler instanceof ServerPlayer player) {
            AdvancementHolder advancement = player.server.getAdvancements().get(MASTER_BAITER);
            if (advancement != null) {
                player.getAdvancements().award(advancement, "bait_catch");
            }
        }
    }

    @Nullable
    private static LureEffect lure(Player angler) {
        TackleBoxProximity.TackleBoxAccess box = TackleBoxProximity.find(angler);
        return box != null && box.getSlot(TackleBoxItemHandler.LURE_SLOT).getItem() instanceof LureItem lure ? lure.getEffect() : null;
    }

    /** A point of wear on what lies in {@code slot}, as a catch gives it there. */
    private static void wear(TackleBoxProximity.TackleBoxAccess box, int slot, Player angler) {
        ItemStack worn = box.getSlot(slot).copy();
        if (worn.isEmpty()) {
            return;
        }
        worn.hurtAndBreak(1, angler, LivingEntity.getSlotForHand(InteractionHand.MAIN_HAND));
        box.setSlot(slot, worn);
    }

    private static boolean inSpot(TackleEntity tackle) {
        return FishingSpotManager.findSpotAt(tackle.level(), tackle.blockPosition()) != null;
    }

    /** The first bait slot that holds a bait, and the table that bait picks the catch from; null with none (or no table for it). */
    @Nullable
    private static Bait bait(Player angler, ServerLevel level) {
        TackleBoxProximity.TackleBoxAccess box = TackleBoxProximity.find(angler);
        if (box == null) {
            return null;
        }
        int slot = TackleBoxItemHandler.BAIT_SLOT_1;
        if (box.getSlot(slot).isEmpty()) {
            slot = TackleBoxItemHandler.BAIT_SLOT_2;
        }
        ItemStack bait = box.getSlot(slot);
        if (bait.isEmpty()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CrabbersDelight.MOD_ID,
                "gameplay/fishing_bait_loot/" + BuiltInRegistries.ITEM.getKey(bait.getItem()).getPath());
        LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        return table == LootTable.EMPTY ? null : new Bait(slot, table);
    }

    private record Bait(int slot, LootTable table) {
    }
}
