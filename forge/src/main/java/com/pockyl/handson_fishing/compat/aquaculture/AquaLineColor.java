package com.pockyl.handson_fishing.compat.aquaculture;

import java.lang.reflect.Field;

import com.mojang.logging.LogUtils;
import com.teammetallurgy.aquaculture.init.AquaItems;
import com.teammetallurgy.aquaculture.item.DyeableItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/**
 * Aquaculture's fishing line is black until dyed, which reads as a dark scratch against water and sky on our rods. An undyed
 * line is a light monofilament instead: on the rod, in the water and in a slot. Dyed lines keep their colour.
 */
final class AquaLineColor {
    /** A pale, slightly warm monofilament. */
    static final int UNDYED = com.pockyl.handson_fishing.look.DyeRamps.UNDYED_LINE;
    private static final Logger LOGGER = LogUtils.getLogger();

    private AquaLineColor() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(AquaLineColor::lighten));
    }

    private static void lighten() {
        if (!(AquaItems.FISHING_LINE.get() instanceof DyeableItem line)) {
            return;
        }
        try {
            // Aquaculture's own class, so its field keeps its name in a released game.
            Field color = DyeableItem.class.getDeclaredField("defaultColor");
            color.setAccessible(true);
            color.setInt(line, UNDYED);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Aquaculture's fishing line keeps its own colour: {}", e.toString());
        }
    }
}
