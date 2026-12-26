package com.pockyl.handson_fishing.compat.pmmo;

import harmonised.pmmo.api.enums.ReqType;
import harmonised.pmmo.core.Core;
import harmonised.pmmo.events.impl.FishHandler;
import harmonised.pmmo.util.Messenger;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import com.pockyl.handson_fishing.compat.ProjectMmo;

/** Project MMO's own calls, behind {@link ProjectMmo}: the only class that touches the mod. */
public final class PmmoBridge {
    private PmmoBridge() {
    }

    public static boolean allows(Player angler, ItemStack rod) {
        if (permitted(angler, rod)) {
            return true;
        }
        Messenger.sendDenialMsg(ReqType.TOOL, angler, rod.getDisplayName());
        return false;
    }

    public static boolean landed(Player angler, ItemStack rod, ItemFishedEvent event) {
        ItemStack held = angler.getMainHandItem();
        if (held != rod && !permitted(angler, held)) {
            // It judges the main hand. Our catch hangs a while, and another tool may be there by now: that one did not fish.
            return true;
        }
        FishHandler.handle(event);
        return !event.isCanceled();
    }

    private static boolean permitted(Player angler, ItemStack tool) {
        return Core.get(angler.level()).isActionPermitted(ReqType.TOOL, tool, angler);
    }
}
