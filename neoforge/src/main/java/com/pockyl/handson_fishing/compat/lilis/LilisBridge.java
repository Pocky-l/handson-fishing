package com.pockyl.handson_fishing.compat.lilis;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.satisfy.lilis_lucky_lures.core.entity.FloatingDebrisEntity;

import com.pockyl.handson_fishing.compat.LilisLuckyLures;

import java.util.List;

/**
 * Lili's Lucky Lures' own calls, behind {@link LilisLuckyLures}: the only class that touches the mod. Its fish pools, books and
 * debris are all {@link FloatingDebrisEntity}; a vanilla hook that brings something up within a block of one calls it, and so does
 * our landing.
 */
public final class LilisBridge {
    private LilisBridge() {
    }

    public static void landed(Vec3 at, Player angler) {
        if (angler.level().isClientSide()) {
            return;
        }
        AABB near = new AABB(at.x - 1.0D, at.y - 1.0D, at.z - 1.0D, at.x + 1.0D, at.y + 1.0D, at.z + 1.0D);
        List<FloatingDebrisEntity> floating = angler.level().getEntitiesOfClass(FloatingDebrisEntity.class, near);
        if (!floating.isEmpty()) {
            floating.get(0).onFishHookInteract(angler);
        }
    }
}
