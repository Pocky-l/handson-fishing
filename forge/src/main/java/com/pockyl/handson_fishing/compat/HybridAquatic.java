package com.pockyl.handson_fishing.compat;

import com.pockyl.handson_fishing.compat.hybridaquatic.HybridAquaticTackle;
import com.pockyl.handson_fishing.compat.hybridaquatic.HybridAquaticTooltips;
import com.pockyl.handson_fishing.rod.HookKind;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * Hybrid Aquatic (Hybrid Labs), optional. Nothing of it is called: its fish come through the fishing table as a vanilla rod's
 * would ({@code compat.md}), and its five hooks go on our hook slot, known by id ({@link HybridAquaticTackle}). Here: what those
 * hooks do on our rod, the wait by the hour and the creature called up at the strike, and their tooltips.
 */
public final class HybridAquatic {
    public static final String MOD_ID = HybridAquaticTackle.NS;
    /** How hard a called-up creature is thrown at the angler: Hybrid Aquatic's own throw, a share of the way and a lift. */
    private static final double THROW = 0.15D;
    private static final double THROW_LIFT = 0.08D;

    private HybridAquatic() {
    }

    public static boolean loaded() {
        return Loaded.VALUE;
    }

    /** With Hybrid Aquatic installed: its hooks' tooltips lose the lines on how its own rods take them. */
    public static void register(IEventBus modBus) {
        if (Loaded.VALUE) {
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, HybridAquaticTooltips::onTooltip);
        }
    }

    /** How many times as long the wait is for a rod with these features now: the barbed hook by day, the glowing one at night. */
    public static float waitScale(List<String> features, Level level) {
        return HybridAquaticTackle.waitScale(features, level.isDay(), level.isNight());
    }

    /**
     * At the strike, with the CreeperMagnet or the ominous hook on: what it calls comes out of the water at the float instead of
     * the catch and is thrown at the angler. Null when the hook calls nothing (or its creature is missing); the creature otherwise.
     */
    @Nullable
    public static Entity callUp(Player angler, HookKind hook, Vec3 at) {
        ResourceLocation id = HybridAquaticTackle.calls(hook);
        if (id == null || !(angler.level() instanceof ServerLevel level) || !ForgeRegistries.ENTITY_TYPES.containsKey(id)) {
            return null;
        }
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
        Entity creature = type == null ? null : type.spawn(level, BlockPos.containing(at), MobSpawnType.MOB_SUMMONED);
        if (creature == null) {
            return null;
        }
        Vec3 between = angler.position().subtract(creature.position());
        creature.setDeltaMovement(between.x * THROW, between.y * THROW + Math.sqrt(between.length()) * THROW_LIFT, between.z * THROW);
        return creature;
    }

    /** Read once, the first time it is asked: the mod list is complete by then. */
    private static final class Loaded {
        static final boolean VALUE = ModList.get().isLoaded(MOD_ID);
    }
}
