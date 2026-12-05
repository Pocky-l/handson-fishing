package com.pockyl.handson_fishing.client.tackle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.angler.FishSizes;
import com.pockyl.handson_fishing.client.rod.HungFish;
import com.pockyl.handson_fishing.client.rod.RodTips;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What a client shows of one tackle, besides its place (the server's, eased between ticks by the entity itself): values eased
 * from what the server syncs (the line's tension, the float's lean), the slack of a line lying on the water, and the ticks the
 * client has seen of the lift. Never a simulation of its own: every look of the tackle is read from here or from the entity.
 */
public final class TackleView {
    /** The line's slack taken a tick by the reel and given back a tick when it stops. */
    private static final float SLACK_TAKEN = 0.15F;
    private static final float SLACK_BACK = 0.02F;
    /** Share of the way to the server's tension and lean eased a tick. */
    private static final float EASE = 0.5F;

    private static final Map<TackleEntity, TackleView> VIEWS = new WeakHashMap<>();
    /** How often the sizes of fish no bobber speaks of any more are dropped (ticks). */
    private static final long PRUNE_TICKS = 100L;
    /** The level the client was in at the last tick, to see it change. */
    private static WeakReference<ClientLevel> seenLevel = new WeakReference<>(null);

    private float tensionOld;
    private float tension;
    private float tiltOld;
    private float tilt;
    private float slack = 1.0F;
    private int liftTicks;
    private TackleState last = TackleState.WIND_UP;
    /** The wake's bookkeeping ({@link WaterCues}): blocks drawn since its last ring, and the tick of it; the line at its top. */
    double wakeTravel;
    int lastWake;
    boolean wasLocked;
    boolean wasRunning;
    /** Head shakes seen of the hooked fish, and the tick of the last one: the rod's jolt ({@code CastMotion}). */
    private int shakes;
    private int shakeTick = -100;
    /** Fish that got away from this line: a change springs the rod up, its load gone. */
    private int escapes;
    private int turns;
    /** The way of the run across the line last tick, how many ticks it has gone on, and how far it was turned. */
    int wasSide;
    int sideAge;
    float sideProgress;

    /** Where the renderer last drew the catch hanging (its hook, down the line from it, its length) and the line leaving the water. */
    Vec3 hungAt = Vec3.ZERO;
    Vector3f hangDown = new Vector3f(0.0F, -1.0F, 0.0F);
    double hungLength;
    int hungTick = -10;
    private boolean hungBefore;
    Vec3 lineFrom = Vec3.ZERO;
    Vec3 lineTip = Vec3.ZERO;
    int lineTick = -10;

    private TackleView() {
    }

    /** The catch hangs out of the water here, {@code down} along its line; true the first time it is seen hanging. */
    public boolean hangs(Vec3 hook, Vector3f down, double length, int tick) {
        hungAt = hook;
        hangDown = new Vector3f(down);
        hungLength = length;
        hungTick = tick;
        boolean first = !hungBefore;
        hungBefore = true;
        return first;
    }

    /** The line leaves the water at {@code from} for the rod's tip at {@code tip}: drops fall from it while it is reeled. */
    public void lineOut(Vec3 from, Vec3 tip, int tick) {
        lineFrom = from;
        lineTip = tip;
        lineTick = tick;
    }

    /** A head shake of the hooked fish was seen at {@code tick}. */
    void shook(int tick) {
        shakes++;
        shakeTick = tick;
    }

    void escaped() {
        escapes++;
    }

    public int escapes() {
        return escapes;
    }

    void turned() {
        turns++;
    }

    /** How many times the fish was turned from a run across: a change is the rod springing back. */
    public int turns() {
        return turns;
    }

    /** How many head shakes were seen: a change is a fresh jolt. */
    public int shakes() {
        return shakes;
    }

    /** Ticks since the last head shake, with the part of a tick. */
    public float shakeAge(TackleEntity tackle, float partialTick) {
        return tackle.tickCount - shakeTick + partialTick;
    }

    public static TackleView of(TackleEntity tackle) {
        return VIEWS.computeIfAbsent(tackle, key -> new TackleView());
    }

    /** Every tackle this client knows, once a tick after the level ticked. */
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level != seenLevel.get()) {
            // Another world or level (a dimension change): what was kept of the old one goes, or it would keep it in memory.
            seenLevel = new WeakReference<>(level);
            RodTips.clear();
            FishSizes.clear();
        }
        HungFish.prune(level);
        if (level == null) {
            AnglerLink.clearClient();
            VIEWS.clear();
            return;
        }
        AnglerLink.pruneClient(level);
        if (level.getGameTime() % PRUNE_TICKS == 0L) {
            FishSizes.prune(level.getGameTime());
        }
        if (minecraft.isPaused()) {
            return;
        }
        for (TackleEntity tackle : AnglerLink.clientTackles()) {
            if (!tackle.isRemoved()) {
                of(tackle).tick(tackle);
            }
        }
    }

    private void tick(TackleEntity tackle) {
        TackleState state = tackle.state();
        tensionOld = tension;
        tension += (tackle.tension() - tension) * EASE;
        tiltOld = tilt;
        tilt += (tackle.tilt() - tilt) * EASE;
        if (state.onWater() && !last.onWater()) {
            // Just down on the water: the line lies on it, slack.
            slack = 1.0F;
        }
        slack = tackle.reeling() ? Math.max(0.0F, slack - SLACK_TAKEN) : Math.min(1.0F, slack + SLACK_BACK);
        liftTicks = state == TackleState.LIFT ? liftTicks + 1 : 0;
        last = state;
        FishSizes.mark(tackle.fishId(), tackle.fishScale(), tackle.level().getGameTime());
        WaterCues.tick(tackle, this);
    }

    /** The line's tension, 0 slack to 1 at its top, eased between ticks. */
    public float tension(float partialTick) {
        return Mth.lerp(partialTick, tensionOld, tension);
    }

    /** How far the float leans toward the line, 0 to 1, eased between ticks. */
    public float tilt(float partialTick) {
        return Mth.lerp(partialTick, tiltOld, tilt);
    }

    /** How slack an empty line lies on the water, 0 drawn straight by the reel to 1 just cast. */
    public float slack() {
        return slack;
    }

    /** Ticks this client has seen of the lift. */
    public int liftAge() {
        return liftTicks;
    }

    /** Ticks flown since the cast left the rod, -1 while it is on the rod or was not cast from a hand. */
    public static float flown(TackleEntity tackle, float partialTick) {
        int launched = tackle.launchTick();
        return launched < 0 ? -1.0F : tackle.tickCount + partialTick - launched;
    }

    /** The tackle's place now, between the ticks. */
    public static Vec3 position(TackleEntity tackle, float partialTick) {
        return tackle.getPosition(partialTick);
    }
}
