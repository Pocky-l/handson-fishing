package com.pockyl.handson_fishing.tackle;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.hands.CrankTurn;
import com.pockyl.handson_fishing.hands.SwingCast;
import com.pockyl.handson_fishing.rod.RodItem;

/**
 * What the server lets tracked hands (VR) do with the rod: the same acts a use of it does, no further, harder or sooner than a
 * mouse player could. Whatever does not fit the tackle's state, and any number that is none, is ignored; every method says whether
 * something came of it. Server only.
 */
public final class HandRules {
    /** Degrees up or down a cast by hand may go: steeper ones only fall at the angler's feet. */
    public static final float MOST_PITCH = 60.0F;
    /** Blocks from the eyes the rod's drawn tip may be, a VR world's scale in it. */
    public static final double TIP_REACH = 3.0D;
    /** Ticks of turning the crank that bring in a line lying on land or a bare hook, which a use takes back at once. */
    static final int BRINGS_IN = 10;

    private HandRules() {
    }

    /**
     * The rod was swung: the line flies that way at once, with no swing back of its own; one still on the rod (a use begun, held
     * while the hand swung) flies now. {@code start}: the tip less the eyes.
     */
    public static boolean cast(Player player, float yaw, float pitch, float strength, Vec3 start) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch) || !Float.isFinite(strength) || !able(player)) {
            return false;
        }
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null) {
            InteractionHand hand = AnglerLink.rodHand(player);
            tackle = hand == null ? null : RodItem.castByHand(player, hand);
        } else if (tackle.state() != TackleState.WIND_UP || !AnglerLink.keeps(tackle, player)) {
            return false;
        }
        if (tackle == null) {
            return false;
        }
        tackle.hands.cast();
        // The tip as the angler sees it, else as from the eyes.
        Vec3 from = reached(player, start, ClipContext.Fluid.ANY);
        // As hard as a use held ever since the last line came in could have made it, and no harder.
        float charged = Cast.held(tackle.pole(), AnglerLink.sinceLine(player));
        Cast.launch(tackle, player, new Cast.Throw(Mth.wrapDegrees(yaw), Mth.clamp(pitch, -MOST_PITCH, MOST_PITCH),
                Mth.clamp(strength, SwingCast.LEAST_STRENGTH, Math.min(SwingCast.MOST_STRENGTH, charged)), from));
        return true;
    }

    /** The rod was lifted: a strike, where a use strikes, a tired catch hoisted out of the water; nothing while there is nothing at the hook. */
    public static boolean lift(Player player) {
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle != null && able(player) && tackle.state() == TackleState.FIGHT) {
            return tackle.hoist();
        }
        if (tackle == null || !able(player) || !tackle.state().biting()) {
            return false;
        }
        tackle.strikeByHand(player);
        return true;
    }

    /**
     * The hands at work while the line is out: the way the rod is held over, how much of a held use the crank is worth, whether the
     * catch is taken by hand, and the rod's tip less the eyes. A rod with no reel has no crank: only its tip pulls.
     */
    public static boolean work(Player player, float heading, float share, boolean takes, Vec3 tip) {
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null || !Float.isFinite(heading) || !Float.isFinite(share)) {
            return false;
        }
        float turns = Mth.clamp(share, 0.0F, 1.0F);
        Vec3 at = reached(player, tip, ClipContext.Fluid.NONE);
        tackle.hands.work(Mth.wrapDegrees(heading), tackle.pole() || turns < CrankTurn.LEAST_SHARE ? 0.0F : turns, takes,
                at == null ? null : tip);
        return true;
    }

    /** The hand closed on the catch: it is landed once it has hung as long as any catch is looked at. */
    public static boolean take(Player player) {
        TackleEntity tackle = AnglerLink.of(player);
        return tackle != null && able(player) && tackle.take(true);
    }

    private static boolean able(Player player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.isSleeping();
    }

    /** The rod's tip, {@code offset} from the eyes, when it is in reach with nothing between; else null. */
    @Nullable
    private static Vec3 reached(Player player, Vec3 offset, ClipContext.Fluid fluid) {
        // Not "greater than": a number that is none is out of reach as well.
        if (!(offset.lengthSqr() <= TIP_REACH * TIP_REACH)) {
            return null;
        }
        Vec3 eyes = player.getEyePosition();
        Vec3 tip = eyes.add(offset);
        ClipContext sight = new ClipContext(eyes, tip, ClipContext.Block.COLLIDER, fluid, player);
        return player.level().clip(sight).getType() == HitResult.Type.MISS ? tip : null;
    }
}
