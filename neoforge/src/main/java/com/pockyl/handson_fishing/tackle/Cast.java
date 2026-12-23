package com.pockyl.handson_fishing.tackle;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.compat.CrabbersDelight;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.rod.RodItem;

/**
 * The cast from the hand: how long the rod swings back, how fast the float leaves (vanilla's throw from where the angler looks,
 * a pole's gentle swing, a reel's whip, a held cast's charge), where it leaves from and where a pole's line is tied.
 */
public final class Cast {
    /** Ticks the rod goes back before the float leaves: a short lift for a pole's swing, over the shoulder for a reel's cast. */
    public static final int POLE_WIND_UP = 5;
    public static final int REEL_WIND_UP = 7;
    /** How fast the float leaves against vanilla's cast: a pole's gentle swing, a reel's whip. */
    public static final double POLE_CAST = 0.55D;
    public static final double REEL_CAST = 1.6D;
    /** A spoon is heavy metal: it flies a third further than a float off the same reel. */
    public static final double SPOON_CAST = 4.0D / 3.0D;
    /** Use held past the swing back keeps the rod drawn back: full after this many ticks more, when the float leaves this much faster. */
    public static final int CHARGE_FULL = 16;
    /** Ticks from a use begun to a full charge, the swing back in them, on any rod. */
    static final int FULL = Math.max(POLE_WIND_UP, REEL_WIND_UP) + CHARGE_FULL;
    public static final float CHARGE_BONUS = 0.35F;
    /** A pole's line in the world, blocks from its tip; the tip is this far ahead of the eyes, at their height. */
    public static final double POLE_LINE = 3.5D;
    /**
     * The same in tracked hands (VR), where the pole is as long as it is seen and its tip where the hand has it: a line so long that
     * a pole raised by the arm lifts it out of the water.
     */
    public static final double HAND_POLE_LINE = 2.2D;
    /**
     * A reel's line, blocks out from the angler (level): a cast run out to it is checked there and drops; a fish never takes more.
     * Under the angler's link (32 blocks), so a long cast is never lost.
     */
    public static final double REEL_LINE = 24.0D;
    public static final double ROD_REACH = 1.2D;
    /** Blocks ahead of the eyes, level, vanilla's cast starts. */
    private static final double START_AHEAD = 0.3D;

    /**
     * How a float is thrown: the way (degrees, as a look), how many times as fast as by a click, and where it leaves from (null:
     * from the eyes, as vanilla's).
     */
    record Throw(float yaw, float pitch, float strength, @Nullable Vec3 start) {
    }

    /** A cast by a tracked hand (VR) goes up by this many degrees: as a mouse player looks up a little to throw far. */
    static final float HAND_LOFT = -20.0F;
    /** What the slowest swing casts of the furthest its tackle can do; a pole's rig drops no nearer than half its short way. */
    static final double HAND_LEAST = 0.13D;
    static final double HAND_LEAST_POLE = 0.5D;
    /** Blocks under the angler's feet at which a cast's length is counted: the water by a bank. */
    private static final double WATER_UNDER = 0.15D;

    private Cast() {
    }

    /**
     * Vanilla's cast from a look along {@code yaw} and {@code pitch}, by {@code scale} (the rod's cast, a pole's or a reel's, the
     * charge): blocks a tick. Without {@code random} its middle, else a little off it as vanilla's.
     */
    static Vec3 velocity(float yaw, float pitch, @Nullable RandomSource random, double scale) {
        float cosYaw = Mth.cos(-yaw * Mth.DEG_TO_RAD - Mth.PI);
        float sinYaw = Mth.sin(-yaw * Mth.DEG_TO_RAD - Mth.PI);
        float cosPitch = -Mth.cos(-pitch * Mth.DEG_TO_RAD);
        float sinPitch = Mth.sin(-pitch * Mth.DEG_TO_RAD);
        Vec3 aim = new Vec3(-sinYaw, Mth.clamp(-(sinPitch / cosPitch), -5.0F, 5.0F), -cosYaw);
        double length = aim.length();
        if (random == null) {
            return aim.scale((0.6D / length + 0.5D) * scale);
        }
        Vec3 velocity = aim.multiply(0.6D / length + random.triangle(0.5D, 0.0103365D), 0.6D / length + random.triangle(0.5D, 0.0103365D),
                0.6D / length + random.triangle(0.5D, 0.0103365D));
        return velocity.scale(scale);
    }

    /** The float leaves the rod the way the angler looks now, by how long the cast was held back. */
    static void launch(TackleEntity tackle, Player player) {
        launch(tackle, player, new Throw(player.getYRot(), player.getXRot(), charged(tackle.charge()), null));
    }

    /**
     * The line leaves a rod swung by a tracked hand: {@code power}, 0 to 1, is the share of its way between the least and the most this
     * tackle can do, the most being a use held to its full charge. The speed is worked out from that length, so the way grows
     * evenly with the hand's speed on every rod, whatever its cast, its line's end and the drag of the air make of it.
     */
    static void launchByHand(TackleEntity tackle, Player player, float yaw, float power, @Nullable Vec3 tip) {
        double worn = Starcatcher.effects(player, ItemStack.EMPTY).cast() * CrabbersDelight.castScale(player);
        double scale = tackle.castScale() * tackle.stats().cast() * worn;
        double most = way(tackle, player, yaw, tip, scale * (1.0F + CHARGE_BONUS));
        double least = tackle.pole() ? HAND_LEAST_POLE : HAND_LEAST;
        double wanted = most * (least + (1.0D - least) * power);
        float low = 0.0F;
        float high = 1.0F + CHARGE_BONUS;
        for (int i = 0; i < 16; i++) {
            float middle = (low + high) * 0.5F;
            if (way(tackle, player, yaw, tip, scale * middle) < wanted) {
                low = middle;
            } else {
                high = middle;
            }
        }
        // A mouse player would have had to hold the use that long: what the hand was quicker by, the fish are later by.
        tackle.owed = Math.max(0, heldFor(tackle.pole(), high) - AnglerLink.sinceLine(player));
        launch(tackle, player, new Throw(yaw, HAND_LOFT, high, tip));
    }

    /** How far, level, from where it starts a cast {@code scale} times vanilla's comes down on water by the angler's feet. */
    private static double way(TackleEntity tackle, Player player, float yaw, @Nullable Vec3 tip, double scale) {
        CastFlight flight = new CastFlight(from(tackle, player, yaw, tip, velocity(yaw, HAND_LOFT, null, scale)));
        double water = player.getY() - WATER_UNDER;
        while (flight.position().y > water && flight.age() < TackleEntity.FLIGHT_LIMIT) {
            flight.step();
        }
        return flight.position().subtract(flight.launch().start()).horizontalDistance();
    }

    /** The float leaves the rod: vanilla's cast, by the rod's cast and the throw; its curve is synced once, and both sides fly it. */
    static void launch(TackleEntity tackle, Player player, Throw thrown) {
        // With Starcatcher: a hat that throws the bobber far speeds our cast too; with Crabber's Delight, its line in the tackle box.
        double worn = Starcatcher.effects(player, ItemStack.EMPTY).cast() * CrabbersDelight.castScale(player);
        Vec3 velocity = velocity(thrown.yaw(), thrown.pitch(), tackle.randomSource(),
                tackle.castScale() * thrown.strength() * tackle.stats().cast() * worn);
        boolean pole = tackle.pole();
        CastFlight.Launch launch = from(tackle, player, thrown.yaw(), thrown.start(), velocity);
        Vec3 start = launch.start();
        tackle.flight = new CastFlight(launch);
        tackle.setPos(start.x, start.y, start.z);
        tackle.getEntityData().set(TackleEntity.DATA_LAUNCH, launch.write());
        // A soft swish for the pole's swing, a sharper one for the reel's whip, and the line hissing off the reel after it.
        tackle.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL,
                pole ? 0.12F : 0.2F, pole ? 1.25F : 1.75F);
        if (!pole) {
            tackle.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_THROW,
                    SoundSource.NEUTRAL, 0.22F, 0.55F + tackle.randomSource().nextFloat() * 0.1F);
        }
        tackle.to(TackleState.FLIGHT);
    }

    private static CastFlight.Launch from(TackleEntity tackle, Player player, float yaw, @Nullable Vec3 tip, Vec3 velocity) {
        boolean pole = tackle.pole();
        Vec3 tether = pole ? poleTip(player, yaw) : null;
        double line = pole ? tackle.poleLine() : 0.0D;
        // From the eyes, also for a pole held so far back that its line would jerk the float along.
        Vec3 start = tip == null || tether != null && tip.distanceTo(tether) > line ? start(player) : tip;
        return new CastFlight.Launch(start, velocity, tether, pole ? line : lineFrom(player, start));
    }

    /** How much faster a cast held back {@code charge} ticks past its swing leaves. */
    static float charged(int charge) {
        return 1.0F + CHARGE_BONUS * Math.min(1.0F, charge / (float) CHARGE_FULL);
    }

    /** Ticks the button has to be held in all for a cast of that strength, the rod's swing back first. */
    static int heldFor(boolean pole, float strength) {
        return (pole ? POLE_WIND_UP : REEL_WIND_UP) + Math.round(Math.max(0.0F, strength - 1.0F) / CHARGE_BONUS * CHARGE_FULL);
    }

    /** Where a flight that met {@code hit} comes to rest: on the water, on top of a block, or just off a wall. */
    static Vec3 landing(CastFlight.Hit hit, Vec3 velocity) {
        if (hit.water() || hit.top()) {
            return hit.at();
        }
        Vec3 back = velocity.multiply(1.0D, 0.0D, 1.0D);
        return back.lengthSqr() < 1.0E-6D ? hit.at() : hit.at().subtract(back.normalize().scale(0.13D));
    }

    /** The line a reel lets out from {@code start}: a tip held far out takes the float no further from the angler than the eyes do. */
    private static double lineFrom(Player player, Vec3 start) {
        return REEL_LINE - Math.max(0.0D, start.subtract(player.position()).horizontalDistance() - START_AHEAD);
    }

    /** Where a pole's tip is taken to be: ahead of the eyes, at their height. */
    public static Vec3 poleTip(Player player) {
        return poleTip(player, player.getYRot());
    }

    /** The same with the pole held out along {@code heading}, degrees. */
    static Vec3 poleTip(Player player, float heading) {
        float yaw = heading * Mth.DEG_TO_RAD;
        return new Vec3(player.getX() - Mth.sin(yaw) * ROD_REACH, player.getEyeY(), player.getZ() + Mth.cos(yaw) * ROD_REACH);
    }

    /** Vanilla's start of a cast: at the eyes, a little to the side. */
    public static Vec3 start(Player player) {
        float yaw = player.getYRot();
        float cosYaw = Mth.cos(-yaw * Mth.DEG_TO_RAD - Mth.PI);
        float sinYaw = Mth.sin(-yaw * Mth.DEG_TO_RAD - Mth.PI);
        return new Vec3(player.getX() - sinYaw * START_AHEAD, player.getEyeY(), player.getZ() - cosYaw * START_AHEAD);
    }

    /** Whether {@code player} still holds use from the cast: the rod stays drawn back. */
    public static boolean charging(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof RodItem;
    }
}
