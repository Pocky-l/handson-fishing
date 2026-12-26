package com.pockyl.handson_fishing.compat.fishingupgrades;

import net.mcreator.fishingupgrades.procedures.ExtraFishEnchProcedure;
import net.mcreator.fishingupgrades.procedures.ExtraTrashEnchProcedure;
import net.mcreator.fishingupgrades.procedures.MeatGatheringEnchProcedure;
import net.mcreator.fishingupgrades.procedures.OreMagnetEnchProcedure;
import net.minecraft.server.level.ServerPlayer;

import com.pockyl.handson_fishing.compat.FishingUpgrades;

/** Fishing Upgrades' own calls, behind {@link FishingUpgrades}: the only class that touches the mod. */
public final class FishingUpgradesBridge {
    private FishingUpgradesBridge() {
    }

    public static void fish(ServerPlayer angler) {
        ExtraFishEnchProcedure.execute(angler.level(), angler.getX(), angler.getY(), angler.getZ(), angler);
    }

    public static void meat(ServerPlayer angler) {
        MeatGatheringEnchProcedure.execute(angler.level(), angler.getX(), angler.getY(), angler.getZ(), angler);
    }

    public static void ores(ServerPlayer angler) {
        OreMagnetEnchProcedure.execute(angler.level(), angler.getX(), angler.getY(), angler.getZ(), angler);
    }

    public static void trash(ServerPlayer angler) {
        ExtraTrashEnchProcedure.execute(angler.level(), angler.getX(), angler.getY(), angler.getZ(), angler);
    }
}
