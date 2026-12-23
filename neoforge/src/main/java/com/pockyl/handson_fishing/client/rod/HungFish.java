package com.pockyl.handson_fishing.client.rod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleEntity;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A caught fish drawn whole on the line: the model of the fish it is (vanilla's or Aquaculture's), hung by its mouth from the
 * hook, head up, its side to the viewer, beating its tail. A stand-in entity of the catch's kind per bobber, never in the world:
 * marked as in water, so every fish renderer draws it upright and swimming instead of lying on its side.
 */
public final class HungFish {
    private static final Map<Integer, Entity> FISH = new HashMap<>();
    /** Every stand-in still in use, a caught fish in a hand (VR) as well; weak, so it holds no level. */
    private static final Set<Entity> STAND_INS = Collections.newSetFromMap(new WeakHashMap<>());
    /**
     * The last id given to a stand-in. A client level gives a new entity id 0, which {@link Entity#getId} refuses, and renderers
     * (the tropical fish's, other mods' through it) ask for it; negative ids never meet the server's.
     */
    private static int lastStandInId;

    private HungFish() {
    }

    /**
     * Draws the fish of {@code catchItem} hanging from {@code hook} (the pose's units, blocks) along {@code hangs} (unit, from the
     * hook down the line), turned side on to {@code toViewer}, at {@code size} of its own; false when the catch has no fish to draw (junk, an unknown kind).
     */
    static boolean draw(int bobberId, Item catchItem, Level level, Vec3 world, PoseStack pose,
            @Nullable net.minecraft.client.renderer.SubmitNodeCollector collector,
            @Nullable net.minecraft.client.renderer.state.level.CameraRenderState camera, int light,
            Vec3 hook, Vector3f hangs, float size, Vec3 toViewer, float time, float partialTick) {
        Entity fish = fish(bobberId, catchItem, level);
        if (fish == null) {
            return false;
        }
        @SuppressWarnings("unchecked")
        EntityRenderer<Entity, net.minecraft.client.renderer.entity.state.EntityRenderState> renderer =
                (EntityRenderer<Entity, net.minecraft.client.renderer.entity.state.EntityRenderState>) Minecraft.getInstance()
                        .getEntityRenderDispatcher().getRenderer(fish);
        if (renderer == null || collector == null || camera == null) {
            return false;
        }
        // The fish's head points up the line; it faces across the view, so the viewer sees its side.
        Vector3f upLine = new Vector3f(hangs).negate();
        Vector3f across = across(toViewer);
        float yaw = (float) (Mth.atan2(-across.x, across.z) * Mth.RAD_TO_DEG);
        face(fish, yaw, world);
        // Ticks drive the tail: twice as fast as it swims, a fish out of the water beats hard.
        fish.tickCount = (int) (time * 2.0F);

        Quaternionf hangUp = new Quaternionf().rotationTo(across, upLine);
        Vector3f mouth = hangUp.transform(mouthOffset(fish, yaw));
        pose.pushPose();
        pose.translate(hook.x, hook.y, hook.z);
        pose.scale(size, size, size);
        pose.translate(-mouth.x, -mouth.y, -mouth.z);
        pose.rotate(hangUp);
        net.minecraft.client.renderer.entity.state.EntityRenderState state = renderer.createRenderState(fish, partialTick);
        state.lightCoords = light;
        renderer.submit(state, pose, collector, camera);
        pose.popPose();
        return true;
    }

    /** How a catch is drawn: its body's middle in the world, its turn (unturned it looks to +Z, its back up) and size. */
    public record Lie(Vec3 middle, Quaternionf turn, float size) {
    }

    /** How the fish {@link #draw} last drew for this bobber hangs from {@code hook} (in the world), or null when it drew none. */
    @Nullable
    static Lie lie(int bobberId, Vec3 hook, Vector3f hangs, float size, Vec3 toViewer) {
        Entity fish = FISH.get(bobberId);
        if (fish == null) {
            return null;
        }
        Vector3f across = across(toViewer);
        float yaw = (float) (Mth.atan2(-across.x, across.z) * Mth.RAD_TO_DEG);
        Quaternionf hangUp = new Quaternionf().rotationTo(across, new Vector3f(hangs).negate());
        Vector3f middle = new Vector3f(0.0F, fish.getBbHeight() / 2.0F, 0.0F).sub(mouthOffset(fish, yaw));
        hangUp.transform(middle).mul(size);
        return new Lie(hook.add(middle.x, middle.y, middle.z), hangUp.rotateY(-yaw * Mth.DEG_TO_RAD), size);
    }

    /** A stand-in of {@code catchItem} for whoever draws it off the hook ({@link #drawAt}); null when it is no fish with a model. */
    @Nullable
    public static Entity standIn(Item catchItem, Level level) {
        EntityType<?> type = LiveFish.typeOf(catchItem).orElse(null);
        Entity fish = type == null ? null : type.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        if (fish == null) {
            return null;
        }
        lastStandInId = lastStandInId <= Integer.MIN_VALUE + 1 ? -1 : lastStandInId - 1;
        fish.setId(lastStandInId);
        // A stand-in of Starcatcher's wears the caught kind: drawn as it, and found again by it next frame.
        Starcatcher.dress(fish, catchItem);
        STAND_INS.add(fish);
        return fish;
    }

    /** Draws a stand-in as {@code lie} has it, its tail at {@code ticks} of its beat; the pose is the level's, {@code camera} its origin. */
    public static void drawAt(Entity fish, Lie lie, Vec3 camera, PoseStack pose,
            net.minecraft.client.renderer.SubmitNodeCollector collector, net.minecraft.client.renderer.state.level.CameraRenderState cameraState, int light,
            float ticks) {
        @SuppressWarnings("unchecked")
        EntityRenderer<Entity, net.minecraft.client.renderer.entity.state.EntityRenderState> renderer =
                (EntityRenderer<Entity, net.minecraft.client.renderer.entity.state.EntityRenderState>) Minecraft.getInstance()
                        .getEntityRenderDispatcher().getRenderer(fish);
        if (renderer == null) {
            return;
        }
        face(fish, 0.0F, lie.middle());
        fish.tickCount = (int) ticks;
        pose.pushPose();
        pose.translate(lie.middle().x - camera.x, lie.middle().y - camera.y, lie.middle().z - camera.z);
        pose.rotate(lie.turn());
        pose.scale(lie.size(), lie.size(), lie.size());
        pose.translate(0.0F, -fish.getBbHeight() / 2.0F, 0.0F);
        net.minecraft.client.renderer.entity.state.EntityRenderState state = renderer.createRenderState(fish, ticks - (int) ticks);
        state.lightCoords = light;
        renderer.submit(state, pose, collector, cameraState);
        pose.popPose();
    }

    /** The way a hung fish faces across the view, so the viewer sees its side. */
    private static Vector3f across(Vec3 toViewer) {
        Vector3f across = new Vector3f((float) toViewer.z, 0.0F, (float) -toViewer.x);
        if (across.lengthSquared() < 1.0E-6F) {
            across.set(1.0F, 0.0F, 0.0F);
        }
        return across.normalize();
    }

    /** About how long the fish of bobber {@code bobberId} is, mouth to tail (blocks), as last drawn; a small fish's when unknown. */
    static double length(int bobberId) {
        Entity fish = FISH.get(bobberId);
        return fish == null ? 0.35D : Math.max(0.25D, fish.getBbWidth() + 0.1D);
    }

    /** About how thick it is, back to belly (blocks), as last drawn. */
    static double thickness(int bobberId) {
        Entity fish = FISH.get(bobberId);
        return fish == null ? 0.15D : fish.getBbHeight();
    }

    /** The stand-in is not needed any more: the catch landed, or the bobber has none. */
    static void forget(int bobberId) {
        FISH.remove(bobberId);
    }

    /**
     * Drops the stand-ins of bobbers gone from {@code level} and of other levels: each stand-in holds its level, so a landed
     * catch's or a left world's would keep that whole world in memory.
     */
    public static void prune(@Nullable Level level) {
        if (!FISH.isEmpty()) {
            FISH.entrySet().removeIf(entry -> level == null || entry.getValue().level() != level
                    || !(level.getEntity(entry.getKey()) instanceof TackleEntity tackle) || tackle.isRemoved());
        }
    }

    /** Whether {@code entity} is a stand-in, on a line or in a hand: drawn as in water (FishPose), upright with its tail swimming. */
    public static boolean hung(Entity entity) {
        return entity.getId() < 0 && STAND_INS.contains(entity);
    }

    @Nullable
    private static Entity fish(int bobberId, Item catchItem, Level level) {
        Entity fish = FISH.get(bobberId);
        if (fish != null && fish.level() == level && LiveFish.itemOf(fish).is(catchItem)) {
            return fish;
        }
        fish = standIn(catchItem, level);
        if (fish == null) {
            FISH.remove(bobberId);
            return null;
        }
        FISH.put(bobberId, fish);
        return fish;
    }

    /** The stand-in at the hook's place (for its light and level), facing {@code yaw}, still. */
    private static void face(Entity fish, float yaw, Vec3 world) {
        fish.setPos(world.x, world.y, world.z);
        fish.xo = world.x;
        fish.yo = world.y;
        fish.zo = world.z;
        fish.setYRot(yaw);
        fish.yRotO = yaw;
        fish.setXRot(0.0F);
        fish.xRotO = 0.0F;
        if (fish instanceof LivingEntity living) {
            living.yBodyRot = yaw;
            living.yBodyRotO = yaw;
            living.yHeadRot = yaw;
            living.yHeadRotO = yaw;
        }
    }

    /** The mouth's place from the fish's own position, as {@link LiveFish#mouth} finds it on a live fish. */
    private static Vector3f mouthOffset(Entity fish, float yaw) {
        Vec3 mouth = LiveFish.mouth(fish, 1.0F).subtract(fish.position());
        return new Vector3f((float) mouth.x, (float) mouth.y, (float) mouth.z);
    }
}
