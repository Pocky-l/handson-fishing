package com.pockyl.handson_fishing.life;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.animal.fish.AbstractFish;

/**
 * How a living fish swims where it is sent (its wander, its school's way, the path finder): vanilla's fish swing round up to 90
 * degrees a tick and keep one speed; ours turn in a curve, a small fish quicker than a big one, slow down while the way lies off
 * their nose, and swim in beats, a push of the tail and a glide, as fish do. On average as fast as vanilla's.
 */
public final class SwimControl extends MoveControl {
    /** Degrees a tick a fish turns at most: a small one, a big one. */
    private static final float TURN_SMALL = 18.0F;
    private static final float TURN_BIG = 7.0F;
    /** The speed while the way lies right behind it, against straight ahead. */
    private static final float TURNING_SPEED = 0.35F;
    /** One beat of the tail, ticks (a small fish, plus this for each cod-size), and its share that pushes. */
    private static final int BEAT = 22;
    private static final int BEAT_GROWS = 10;
    private static final float PUSH_SHARE = 0.35F;
    private static final float PUSH = 1.45F;
    private static final float GLIDE = 0.75F;

    private final AbstractFish fish;
    private final float turn;
    private final int beat;
    private final int offset;

    SwimControl(AbstractFish fish) {
        super(fish);
        this.fish = fish;
        float size = Swim.size(fish);
        this.turn = Clamp.clamp(Mth.lerp((size - 0.6F) / 1.4F, TURN_SMALL, TURN_BIG), TURN_BIG, TURN_SMALL);
        this.beat = BEAT + Math.round(BEAT_GROWS * size);
        this.offset = fish.getRandom().nextInt(beat);
    }

    /** Puts {@code fish} on our swimming if it swims as vanilla's fish do; another mod's own control is left alone. */
    static void put(AbstractFish fish) {
        MoveControl control = fish.getMoveControl();
        if (!(control instanceof SwimControl) && control.getClass().getEnclosingClass() == AbstractFish.class) {
            fish.moveControl = new SwimControl(fish);
        }
    }

    @Override
    public void tick() {
        if (fish.isEyeInFluid(FluidTags.WATER)) {
            // Vanilla's lift: a fish left alone drifts up a little.
            fish.setDeltaMovement(fish.getDeltaMovement().add(0.0D, 0.005D, 0.0D));
        }
        if (operation != Operation.MOVE_TO || fish.getNavigation().isDone()) {
            fish.setSpeed(0.0F);
            return;
        }
        double dx = wantedX - fish.getX();
        double dy = wantedY - fish.getY();
        double dz = wantedZ - fish.getZ();
        float off = 0.0F;
        if (dx != 0.0D || dz != 0.0D) {
            float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
            off = Math.abs(Mth.wrapDegrees(yaw - fish.getYRot()));
            fish.setYRot(rotlerp(fish.getYRot(), yaw, turn));
            fish.yBodyRot = fish.getYRot();
        }
        // It turns before it speeds off: slower the further off its nose the way lies.
        float turning = Mth.lerp(Math.min(off, 120.0F) / 120.0F, 1.0F, TURNING_SPEED);
        float wanted = (float) (speedModifier * fish.getAttributeValue(Attributes.MOVEMENT_SPEED)) * turning * beat();
        fish.setSpeed(Mth.lerp(0.125F, fish.getSpeed(), wanted));
        if (dy != 0.0D) {
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            fish.setDeltaMovement(fish.getDeltaMovement().add(0.0D, fish.getSpeed() * (dy / distance) * 0.1D, 0.0D));
        }
    }

    /** The push or the glide of the tail now. */
    private float beat() {
        int at = Math.floorMod(fish.tickCount + offset, beat);
        return at < beat * PUSH_SHARE ? PUSH : GLIDE;
    }
}
