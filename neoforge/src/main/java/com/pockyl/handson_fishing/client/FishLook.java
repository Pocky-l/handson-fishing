package com.pockyl.handson_fishing.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.Fillets;
import com.pockyl.handson_fishing.angler.FishSizes;
import com.pockyl.handson_fishing.client.journal.AnglerJournal;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.HashSet;
import java.util.Set;

/**
 * A fish looks its weight: the one at a hook is drawn at its weight's size (its bobber says it), a landed fish's item too, on
 * the ground, in an item frame, on Aquaculture's fish mount and in the hands (not in slots). A landed fish's tooltip shows its stars, and a giant is named so.
 */
public final class FishLook {
    /** In the player's own first-person hands a giant would hide the view: no bigger than this. */
    private static final float FIRST_PERSON_MAX = 1.3F;
    /** Held by another player or in an item frame a monster would fill the room: a trophy, but no bigger than this. */
    private static final float HELD_OR_FRAMED_MAX = 3.0F;

    private FishLook() {
    }

    /** 1.21.11 line: a fish's grown size and mouth, kept in its render state (the event that draws it sees no entity). */
    private static final net.minecraft.util.context.ContextKey<float[]> GROWN = new net.minecraft.util.context.ContextKey<>(
            HandsOnFishing.id("fish_grown"));
    /** 1.21.11 line: an item render state that knows the size its stack is drawn at ({@code mixin.client}). */
    public interface Weighed {
        void handsonFishing$scale(float scale);

        float handsonFishing$scale();
    }

    /** A mounted fish's scale, for Aquaculture's mount renderer. */
    public static final net.minecraft.util.context.ContextKey<Float> MOUNT_SCALE = new net.minecraft.util.context.ContextKey<>(
            HandsOnFishing.id("mount_scale"));

    public static void extract(net.minecraft.world.entity.LivingEntity entity, net.minecraft.client.renderer.entity.state.LivingEntityRenderState state) {
        state.setRenderData(GROWN, null);
        if (!(entity instanceof AbstractFish fish)) {
            return;
        }
        float scale = FishSizes.of(fish.getId(), fish.level().getGameTime());
        if (scale != 1.0F) {
            // Grown about its mouth, so the mouth stays on the hook however big the body behind it.
            Vec3 mouth = LiveFish.mouth(fish, state.partialTick).subtract(fish.getPosition(state.partialTick));
            state.setRenderData(GROWN, new float[] {(float) mouth.x, (float) mouth.y, (float) mouth.z, scale});
        }
    }

    public static void onPre(RenderLivingEvent.Pre<?, ?, ?> event) {
        float[] grown = event.getRenderState().getRenderData(GROWN);
        if (grown == null) {
            return;
        }
        event.getPoseStack().pushPose();
        event.getPoseStack().translate(grown[0], grown[1], grown[2]);
        event.getPoseStack().scale(grown[3], grown[3], grown[3]);
        event.getPoseStack().translate(-grown[0], -grown[1], -grown[2]);
    }

    public static boolean grownInView(Entity entity, Frustum frustum, double x, double y, double z) {
        float scale = 1.0F;
        if (entity instanceof AbstractFish fish) {
            scale = FishSizes.of(fish.getId(), fish.level().getGameTime());
        } else if (entity instanceof ItemEntity item) {
            scale = itemScale(item.getItem(), ItemDisplayContext.GROUND);
        } else {
            ItemStack mounted = Aquaculture.mountedFish(entity);
            if (mounted != null) {
                scale = mountScale(mounted);
            }
        }
        if (scale <= 1.0F) {
            return false;
        }
        AABB box = entity.getBoundingBox();
        AABB grown = box.inflate(Math.max(box.getXsize(), box.getYsize()) * scale);
        double seen = grown.getSize() * 64.0D * Entity.getViewScale();
        return entity.distanceToSqr(x, y, z) < seen * seen && frustum.isVisible(grown);
    }

    public static void onPost(RenderLivingEvent.Post<?, ?, ?> event) {
        if (event.getRenderState().getRenderData(GROWN) != null) {
            event.getPoseStack().popPose();
        }
    }

    /** The scale a fish on Aquaculture's mount is drawn at: its item's weight, as in an item frame. */
    public static float mountScale(ItemStack mounted) {
        return itemScale(mounted, ItemDisplayContext.FIXED);
    }

    /** The scale a stack is drawn at in this place: its weight's, slots and the GUI left as they are. */
    public static float itemScale(ItemStack stack, ItemDisplayContext context) {
        if (context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE || stack.isEmpty() || Catches.weight(stack) < 0.0D) {
            return 1.0F;
        }
        float scale = Catches.scale(stack);
        if (context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
            scale = Math.min(scale, FIRST_PERSON_MAX);
        } else if (context != ItemDisplayContext.GROUND) {
            scale = Math.min(scale, HELD_OR_FRAMED_MAX);
        }
        return scale;
    }

    /** Stars right under a landed fish's name, a giant's mark beside them. */
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        int stars = Catches.stars(stack);
        if (stars <= 0) {
            return;
        }
        MutableComponent line = AnglerJournal.stars(stars);
        if (Catches.giant(stack)) {
            line.append(Component.literal(" ")).append(Component.translatable("tooltip." + HandsOnFishing.MOD_ID + ".giant")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        event.getToolTip().add(Math.min(1, event.getToolTip().size()), line);
        // Aquaculture shows a fish's weight itself, and so does Starcatcher on a fish it keeps its info on; else the mod says it.
        double weight = Catches.weight(stack);
        if (!Aquaculture.loaded() && weight > 0.0D && !Starcatcher.showsWeight(stack)) {
            event.getToolTip().add(Math.min(2, event.getToolTip().size()), Component.translatable("tooltip." + HandsOnFishing.MOD_ID + ".weight",
                    Catches.pounds(weight)).withStyle(ChatFormatting.GRAY));
        }
        // What the knife gives for it, as plainly as its size: a big fish is paid by its size.
        int fillets = Fillets.left(stack, false);
        if (fillets > 0) {
            String key = Fillets.isCut(stack) ? "fillets_left" : "fillets";
            event.getToolTip().add(Math.min(3, event.getToolTip().size()),
                    Component.translatable("tooltip." + HandsOnFishing.MOD_ID + "." + key, fillets).withStyle(ChatFormatting.GRAY));
        }
    }
}
