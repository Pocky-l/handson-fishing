package com.pockyl.handson_fishing.angler;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Aquaculture;

/**
 * The journal's first goals that no catch counts, marked on the angler once: the first rod blank, the first cast of a rod
 * built by hand, and the first fish cut into fillets. Also the journal's gift: the first rod blank in the inventory, crafted or found, earns the
 * hidden advancement {@link #FIRST_ROD}, whose reward puts the journal in the bag; the hint says so.
 */
public final class FirstSteps {
    public static final String BLANK = "blank";
    public static final String CAST = "cast";
    public static final String FILLET = "fillet";
    public static final ResourceLocation FIRST_ROD = new ResourceLocation(HandsOnFishing.MOD_ID, "first_rod");
    /** After the recipe unlock toasts and the pickup sound, so the line is read on its own. */
    private static final int JOURNAL_HINT_DELAY = 20;

    private FirstSteps() {
    }

    /** {@code player} cast a line. */
    public static void cast(Player player) {
        mark(player, CAST);
    }

    /** Fillets taken out of a crafting grid: a fish was cut. */
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        ItemStack fillet = Aquaculture.fillet(1);
        if (!fillet.isEmpty() && event.getCrafting().is(fillet.getItem())) {
            mark(event.getEntity(), FILLET);
        }
    }

    /** The journal was given with the first rod blank: tell where it went. */
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (FIRST_ROD.equals(event.getAdvancement().getId())) {
            Hints.tell(event.getEntity(), Hints.JOURNAL, JOURNAL_HINT_DELAY);
            mark(event.getEntity(), BLANK);
        }
    }

    private static void mark(Player player, String step) {
        if (player instanceof ServerPlayer angler && AnglerProgress.of(angler).first(step)) {
            AnglerNetwork.sync(angler);
        }
    }
}
