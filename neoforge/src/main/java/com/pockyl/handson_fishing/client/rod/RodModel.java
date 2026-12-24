package com.pockyl.handson_fishing.client.rod;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.tackle.AnglerLink;

/**
 * What replaces a rod item's model: the rod composed of what the stack carries, as it is held or cast. Put in place of the
 * baked model itself, so a resource pack that remodels these rods changes nothing here; packs can still change our part models.
 */
final class RodModel extends BakedModelWrapper<BakedModel> {
    private final ItemOverrides overrides;

    /**
     * {@code plainLook}: the item's look with nothing known of the stack (the bare blank, a retired rod as phase 1 showed it);
     * {@code plain}: that look composed, or the item's own model when it could not be composed yet (see {@link RodLibrary}).
     */
    RodModel(RodLibrary library, RodLibrary.Look plainLook, BakedModel plain) {
        super(plain);
        this.overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity entity,
                    int seed) {
                RodParts parts = RodParts.of(stack);
                ComposedRod rod = parts == null ? null : library.composed(new RodLibrary.Look(parts.material(), parts.skin(),
                        parts.reel(), parts.line(), isCast(stack, entity)));
                if (rod == null) {
                    rod = library.composed(plainLook);
                }
                return rod != null ? rod : originalModel;
            }
        };
    }

    @Override
    public ItemOverrides getOverrides() {
        return overrides;
    }

    /**
     * Vanilla's "cast" rule: the holder fishes, and this stack is the rod in use (the main hand's first). The stack drawn is the one
     * in the hand, or the same rod a moment old: the first-person hand keeps the stack it had until its next tick, after the
     * server sent the hand anew.
     */
    static boolean isCast(ItemStack stack, @Nullable LivingEntity entity) {
        if (!(entity instanceof Player player) || !AnglerLink.fishing(player)) {
            return false;
        }
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        boolean mainRod = main.getItem() instanceof FishingRodItem;
        if (stack == main || stack == off) {
            return stack == main || !mainRod;
        }
        return sameRod(stack, main) || !mainRod && sameRod(stack, off);
    }

    private static boolean sameRod(ItemStack stack, ItemStack inHand) {
        RodParts parts = RodParts.of(stack);
        return parts != null && parts.equals(RodParts.of(inHand));
    }
}
