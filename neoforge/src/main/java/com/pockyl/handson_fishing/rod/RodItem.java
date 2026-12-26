package com.pockyl.handson_fishing.rod;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.angler.FirstSteps;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.compat.ProjectMmo;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingSounds;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;


/**
 * Our rod: crafted as a bare blank and built up by hand in its held scene. A fishing rod of its own: its hook, bait, line and
 * bobber in its four tackle slots ({@link RodTackle}, the tag Aquaculture's rods use, so Aquaculture's hooks and bait go on it
 * too), its blank's material (and with it uses, enchantability and repair), its reel and its lure on the stack ({@link RodData}).
 */
public final class RodItem extends FishingRodItem {
    /** A cast may be held back as long as the player likes, as a bow is drawn. */
    private static final int USE_FOREVER = 72000;
    public RodItem(Properties properties) {
        super(properties.durability(BlankMaterials.uses(RodMaterial.WOODEN))
                // 1.21.1: a stack is damageable by its components, not by the item: never wearing is "unbreakable", unsaid.
                .component(net.minecraft.core.component.DataComponents.UNBREAKABLE, new net.minecraft.world.item.component.Unbreakable(false)));
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return BlankMaterials.uses(RodData.material(stack));
    }

    /** Our rods never wear out: nothing that harms an item leaves a mark on them. */
    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    /** Old rods worn before they stopped wearing show as new. */
    @Override
    public int getDamage(ItemStack stack) {
        return 0;
    }

    @Override
    public void setDamage(ItemStack stack, int damage) {
        super.setDamage(stack, 0);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return false;
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return BlankMaterials.enchantability(RodData.material(stack));
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return BlankMaterials.repair(RodData.material(stack)).test(repair);
    }

    /** "Rod Blank" until a line is on, then "Fishing Rod"; the material in front of either. */
    @Override
    public Component getName(ItemStack stack) {
        String state = RodData.hasLine(stack) ? "rigged" : "blank";
        return Component.translatable(getDescriptionId() + "." + state + "." + RodData.material(stack).modelName());
    }

    /**
     * Casts the mod's tackle once a line is on; until then the action bar says what is missing. A cast baits a bare hook from the
     * off hand (a worm, any bait), as an angler does before the throw. Cast, a use reels the line in, strikes a taking fish or a
     * snag, and reels a hooked one; held, the game repeats it, so the reel turns while the button is down and stops when it is
     * let go ({@link TackleEntity#use}). On the rod, in the air, on land or a bare hook, a use takes the tackle back at once. The
     * arm does not swing at the cast: the rod's own cast motion plays instead. Vanilla's casting is never used.
     */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        TackleEntity out = AnglerLink.of(player);
        if (out != null) {
            return new InteractionResultHolder<>(useLine(level, player, out), stack);
        }
        if (CastGuard.held(player)) {
            // Still the button held from reeling in the last fish: no cast until it is let go.
            return InteractionResultHolder.fail(stack);
        }
        Component missing = RodData.missing(stack);
        if (missing != null) {
            if (!level.isClientSide) {
                player.displayClientMessage(missing, true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (!ProjectMmo.allows(player, stack)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            cast(level, player, hand);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        player.gameEvent(GameEvent.ITEM_INTERACT_START);
        // Held from here, the button charges the cast (the tackle reads it) instead of repeating a use that would take the float
        // straight back off the rod.
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** The rod in {@code hand} casts: the bait on, the tackle on the rod, the first casts' hints. Server only. */
    private static TackleEntity cast(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand == InteractionHand.MAIN_HAND) {
            baitFromOffhand(player, stack);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.NEUTRAL, 0.5F,
                0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        TackleEntity tackle = TackleEntity.cast(player, stack);
        FirstSteps.cast(player);
        if (!tackle.baited() && !tackle.spoon()) {
            Hints.tell(player, Hints.NO_BAIT);
        }
        return tackle;
    }

    /**
     * A tracked hand (VR) swung the rod in {@code hand} with no line out: a cast as a use makes one, but that nothing holds it back. The
     * tackle, still on the rod, or null when the rod does not cast (what is missing is told). Server only.
     */
    @Nullable
    public static TackleEntity castByHand(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof RodItem)) {
            return null;
        }
        Component missing = RodData.missing(stack);
        if (missing != null) {
            player.displayClientMessage(missing, true);
            return null;
        }
        if (!ProjectMmo.allows(player, stack)) {
            return null;
        }
        TackleEntity tackle = cast(player.level(), player, hand);
        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        player.gameEvent(GameEvent.ITEM_INTERACT_START);
        return tackle;
    }

    /** A use while the line is out: the tackle takes it (a turn of the reel, a strike), or the rod takes the tackle back. */
    public static InteractionResult useLine(Level level, Player player, TackleEntity out) {
        if (out.use(player)) {
            return InteractionResult.CONSUME;
        }
        if (!level.isClientSide) {
            out.retrieve();
        }
        player.gameEvent(GameEvent.ITEM_INTERACT_FINISH);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * A use of our rod while its line is out is taken here, before the item's own use. The rod has a use duration (the held
     * cast), and after a use of such an item that does not start using, vanilla sends the angler's whole inventory anew: every
     * repeat of a held use would hand the client a new rod stack, and its first-person hand would draw the old one, uncast, until
     * its next tick. A button still held when the line came in is taken here too ({@link CastGuard}).
     */
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getItemStack().getItem() instanceof RodItem)) {
            return;
        }
        Player player = event.getEntity();
        TackleEntity out = AnglerLink.of(player);
        if (out != null) {
            event.setCanceled(true);
            event.setCancellationResult(useLine(event.getLevel(), player, out));
        } else if (!player.isSecondaryUseActive() && CastGuard.held(player)) {
            // Still held from the last cast: taken here, or the same press would go on to the off hand and eat the bait in it.
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    @Override
    public int getUseDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity entity) {
        return USE_FOREVER;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        // The rod's own cast pose shows the charge (CastMotion).
        return UseAnim.NONE;
    }

    /**
     * A bare hook takes one bait from the off hand before the cast (the tackle reads the bait as it is cast: its lure speed counts).
     * Only on a hook, never over a bait already on, never on a rod held in the off hand.
     */
    public static boolean baitFromOffhand(Player player, ItemStack rod) {
        ItemStack offhand = player.getOffhandItem();
        if (offhand.isEmpty() || offhand == rod) {
            return false;
        }
        var tackle = RodSlots.tackle(rod);
        if (!tackle.get(RodTackle.BAIT).isEmpty() || !tackle.mayPlace(RodTackle.BAIT, offhand)) {
            return false;
        }
        tackle.set(RodTackle.BAIT, offhand.copyWithCount(1));
        if (!player.getAbilities().instabuild) {
            offhand.shrink(1);
        }
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), FishingSounds.BAIT.get(), SoundSource.PLAYERS, 1.0F,
                0.95F + player.getRandom().nextFloat() * 0.1F);
        return true;
    }

    /**
     * The same rod in the same slot is never lowered and raised again when its tackle changes (a bait taken from the off hand at
     * the cast, one used by a fish): the first-person hand would keep drawing the old stack, not cast, and the line would leave a
     * guess at the hand instead of the tip.
     */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }
}
