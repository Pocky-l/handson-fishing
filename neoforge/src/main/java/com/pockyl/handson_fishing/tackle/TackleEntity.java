package com.pockyl.handson_fishing.tackle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.fml.loading.FMLLoader;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.port.Clamp;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.hands.CrankTurn;
import com.pockyl.handson_fishing.registry.FishingEntities;
import com.pockyl.handson_fishing.rod.CastGuard;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.rod.TackleTable;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * What our rod casts: the float, the hook under it and the line to the rod. An entity of its own, no fishing hook: vanilla's and
 * other mods' fishing never see it, and it is never in {@code player.fishing} ({@link AnglerLink} knows who has it out).
 *
 * <p>This class holds the tackle's data, its sync and the dispatch to its states. The server decides everything through one state
 * machine ({@link TackleState}, each state a {@link TackleState.Behaviour} of its own, made per tackle); every change goes through
 * {@link #to}, which syncs the state and sends clients its event for their cues. What is coming to the bait or on the line is
 * the cast's {@link Catch}; the cast itself is {@link Cast} and {@link CastFlight}, the float on the water {@link FloatPhysics}.
 * The float is moved by the server alone and its place is sent every tick; a client never moves it by itself except along the
 * known curve of the cast ({@link TackleTrack}), so the float never flickers or jumps between two simulations. Not saved: a world
 * loaded with a line out has none.
 */
public final class TackleEntity extends Entity implements IEntityWithComplexSpawn {
    /** How far under the surface a float at rest sits: a pixel into the water, its cap's row and antenna above it. */
    public static final double SIT = 0.06D;
    /** How deep the hook hangs under the float: what the water allows, a hand's width off the bottom, within these. */
    public static final double MIN_DEPTH = 0.25D;
    public static final double MAX_DEPTH = 1.2D;
    /**
     * Ticks a use keeps the reel turning. The game repeats a held use every 4 ticks (as it places blocks with the button held), so
     * the reel turns while the button is down and stops within a quarter second of letting go.
     */
    public static final int REEL_HOLD = 5;
    /** Ticks a float lies on land before it is gone, as vanilla's; ticks a cast may fly at most, then it falls as on land. */
    static final int GROUND_LIFE = 1200;
    static final int FLIGHT_LIMIT = 200;
    /** In tracked hands: slack a cast leaves in a reel's line, the least of it out, blocks. */
    private static final double LANDS_SLACK = 0.4D;
    private static final double LEAST_LINE = 1.0D;
    /** Blocks a pole's rod and line give under a fish until it pulls in full. */
    static final double GIVES = 0.8D;
    /** Blocks (level) from the angler at which a raised pole has brought its rig to hand. */
    static final double COMES_TO_HAND = 1.7D;
    /** The tip this far over the angler's eyes is a raised rod. */
    private static final double RAISED = 0.15D;

    /** Entity events: a state entered is {@link #STATE_EVENT} plus its index; the rest are cues within a state. */
    public static final byte STATE_EVENT = 64;
    /** The angler's held button must be let go before the next cast (the line came in under it). */
    public static final byte GUARD_EVENT = 40;
    /** A nibble: the float twitches. */
    public static final byte NIBBLE_EVENT = 41;
    /** The fish let go of the bait or left the line: a swirl where it was. */
    public static final byte GONE_EVENT = 42;
    /** The hooked fish shakes its head: the line jolts, the rod is snapped down. */
    public static final byte SHAKE_EVENT = 43;
    /** The hook tore out of the fish's mouth: the angler forced the line at its top. */
    public static final byte TORN_EVENT = 44;
    /** The fish shook the hook off a slack line. */
    public static final byte THROWN_EVENT = 45;
    /** The fish was turned from its run across the line: the rod held over against it. */
    public static final byte TURNED_EVENT = 46;

    /** Blocks over the bottom junk on the hook draws the float down to ({@code FightStates}). */
    public static final double JUNK_SINK_OVER = 0.65D;

    static final byte REELING = 1;
    static final byte RUNNING = 2;
    static final byte HOLDS = 4;
    static final byte SLIPPING = 8;
    static final byte LOCKED = 16;
    /** The tired fish is at the top, thrashing: one more turn lifts it. */
    static final byte SURFACED = 32;
    /** The hook is near tearing out: the line sings. */
    static final byte TEARING = 64;
    /** The catch hangs out of the water until the angler's tracked hand (VR) takes it, or its time is up. */
    static final byte WAITS = -128;

    private static final EntityDataAccessor<Byte> DATA_STATE = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<CompoundTag> DATA_LAUNCH = SynchedEntityData.defineId(TackleEntity.class,
            com.pockyl.handson_fishing.registry.FishingEntities.COMPOUND_TAG);
    static final EntityDataAccessor<Byte> DATA_FLAGS = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.BYTE);
    static final EntityDataAccessor<Float> DATA_TENSION = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.FLOAT);
    /** How far the float leans toward the line, 0 upright to 1 (a snag, a fish's pull). */
    static final EntityDataAccessor<Float> DATA_TILT = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.FLOAT);
    static final EntityDataAccessor<ItemStack> DATA_CATCH = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.ITEM_STACK);
    static final EntityDataAccessor<Float> DATA_SIZE = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.FLOAT);
    static final EntityDataAccessor<Integer> DATA_FISH = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Float> DATA_WEIGHT = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.FLOAT);
    /** How big the fish at the hook is drawn, by its weight (1: its kind's usual size). */
    static final EntityDataAccessor<Float> DATA_FISH_SCALE = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.FLOAT);
    static final EntityDataAccessor<Float> DATA_DEPTH = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.FLOAT);
    /** A run across the line ({@link FishFight#side()}): its way times 1 + its turn in hundredths (1 to 101); 0 for none. */
    static final EntityDataAccessor<Byte> DATA_SIDE = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.BYTE);
    /** Whether the float hangs in the air on its cloud: a client makes no water of its cues then. */
    private static final EntityDataAccessor<Boolean> DATA_ALOFT = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.BOOLEAN);
    /** Blocks of line out from a rod in a tracked hand, so that it is drawn as slack or taut as it is; 0 with none, and in a reel's fight. */
    private static final EntityDataAccessor<Float> DATA_LINE = SynchedEntityData.defineId(TackleEntity.class, EntityDataSerializers.FLOAT);

    /** A client's cues for the tackle's events; nothing on a dedicated server. */
    private static BiConsumer<TackleEntity, Byte> cues = (tackle, id) -> {
    };

    // Both sides.
    @Nullable
    private UUID anglerId;
    private int anglerEntity = -1;
    @Nullable
    private Player angler;
    /** The rod as it was cast: its look and its stats for the whole cast (its parts cannot change while the line is out). */
    private ItemStack rod = ItemStack.EMPTY;
    /** The hand it was cast from: of two rods alike, that one is the line's. The server's. */
    private InteractionHand castHand = InteractionHand.MAIN_HAND;
    private boolean pole;
    private boolean floats = true;
    private boolean baited;
    /** A spoon on the line's end: no float, no bait, reeled under the water. */
    private boolean spoon;
    /** A cloud float is on: over a drop it holds the line's end up, and the air there is fished ({@link WaterSurface#cloud}). */
    private boolean cloud;
    @Nullable
    CastFlight flight;
    /** Ticks left of the reel turning: the server's to reel, the own client's to show it at once. */
    int reelTicks;

    // The server's.
    /** What each state does for this tackle: made per tackle, so each keeps its own counters. */
    private final Map<TackleState, TackleState.Behaviour> behaviours = TackleState.behaviours();
    private TackleState state = TackleState.WIND_UP;
    int stateTicks;
    /** The tick of the last use of the rod: one long after it is a fresh press of the button. */
    private int lastUse = -REEL_HOLD;
    /** What the angler's tracked hands do at the line. */
    final HandLine hands = new HandLine();
    /** Blocks from a reel's rod tip to the float with the line straight, while tracked hands have the rod; NaN before it is known. */
    private double lineOut = Double.NaN;
    /** The tick the float leaves the rod; pushed on while use is held. */
    int windUp;
    /** The catch was landed: never a second time, however the tackle ends. The server's. */
    boolean landed;
    /** Ticks the bait lies longer before anything comes: what a cast by hand left sooner than the button could have. */
    int owed;
    final FloatPhysics water = new FloatPhysics();
    /** The water under the float, surface to floor (blocks, as far as 8 down); NaN before it is measured. */
    double waterDepth = Double.NaN;
    /** What is coming to the bait or on the line. */
    Catch onLine;

    // A client's.
    private final TackleTrack track = new TackleTrack();

    public TackleEntity(EntityType<? extends TackleEntity> type, Level level) {
        super(type, level);
    }

    /** Sets where a client's cues for the tackle's events go. */
    public static void cues(BiConsumer<TackleEntity, Byte> handler) {
        cues = handler;
    }

    /** A cast from {@code player}'s hand: the float waits on the rod while it swings back. Server only. */
    public static TackleEntity cast(Player player, ItemStack rod) {
        TackleEntity tackle = new TackleEntity(FishingEntities.TACKLE.get(), player.level());
        tackle.setAngler(player, rod);
        tackle.windUp = tackle.baseWindUp();
        Vec3 start = Cast.start(player);
        tackle.snapTo(start.x, start.y, start.z, player.getYRot(), 0.0F);
        player.level().addFreshEntity(tackle);
        return tackle;
    }

    /** A tackle put straight down at {@code at} in {@code state} (on the water, sinking): for the tests. */
    public static TackleEntity placed(Player player, ItemStack rod, Vec3 at, TackleState state) {
        TackleEntity tackle = new TackleEntity(FishingEntities.TACKLE.get(), player.level());
        tackle.setAngler(player, rod);
        tackle.snapTo(at.x, at.y, at.z, player.getYRot(), 0.0F);
        tackle.state = state;
        tackle.entityData.set(DATA_STATE, (byte) state.ordinal());
        player.level().addFreshEntity(tackle);
        if (state.onWater()) {
            FloatPhysics.measure(tackle);
        }
        tackle.behaviour(state).enter(tackle);
        return tackle;
    }

    private void setAngler(Player player, ItemStack cast) {
        angler = player;
        anglerId = player.getUUID();
        anglerEntity = player.getId();
        castHand = cast == player.getOffhandItem() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        readRod(cast.copy());
        onLine = new Catch(this, rod);
    }

    private void readRod(ItemStack cast) {
        rod = cast;
        pole = isPole(rod);
        // A spoon takes the line's end in place of the float and the hook; a pole cannot cast one.
        spoon = !pole && RodData.hasLure(rod);
        floats = !spoon && !RodTackle.bobber(rod).isEmpty();
        ItemStack bait = RodTackle.bait(rod);
        // An empty bucket on the hook (Starcatcher's way to catch a fish alive) is no bait to a fish.
        baited = !spoon && !bait.isEmpty() && !Starcatcher.liveBait(bait);
        cloud = floats && TackleStats.of(rod).features().contains(TackleTable.AIR);
    }

    /** Whether {@code rod} has its line tied to the tip, with no reel to let it out. */
    public static boolean isPole(ItemStack rod) {
        return rod.getItem() instanceof RodItem && RodData.reelKind(rod) == null;
    }

    // ---- What both sides read ----

    public TackleState state() {
        return level().isClientSide() ? TackleState.byId(entityData.get(DATA_STATE)) : state;
    }

    @Nullable
    public Player angler() {
        if (level().isClientSide() && (angler == null || angler.isRemoved())) {
            angler = level().getEntity(anglerEntity) instanceof Player player ? player : null;
        }
        return angler;
    }

    /** The rod as it was cast. */
    public ItemStack rod() {
        return rod;
    }

    InteractionHand castHand() {
        return castHand;
    }

    public TackleStats stats() {
        return TackleStats.of(rod);
    }

    public boolean pole() {
        return pole;
    }

    /** Whether a float holds the hook up; a bare hook sinks. */
    public boolean floats() {
        return floats;
    }

    public boolean baited() {
        return baited;
    }

    /** Whether a spoon is on the line's end: cast further, reeled under the water, only predators take it. */
    public boolean spoon() {
        return spoon;
    }

    /** Whether a cloud float is on the line: cast out over a drop, it hangs in the air. */
    public boolean cloud() {
        return cloud;
    }

    /** Whether the float hangs in the air on its cloud: no water under it, the air itself is fished. */
    public boolean aloft() {
        return entityData.get(DATA_ALOFT);
    }

    /**
     * The cloud float comes to hang where it is: from now it rides the air round it as a float rides water, and waits for a bite.
     * Public for the tests.
     */
    public void hover() {
        entityData.set(DATA_ALOFT, true);
        WaterSurface.cloud(level(), getId(), position().add(0.0D, SIT, 0.0D));
        setDeltaMovement(Vec3.ZERO);
        water.stop();
        waterDepth = WaterSurface.CLOUD_DEPTH;
        to(TackleState.WAIT);
    }

    /** The float is off its cloud: fallen, on land, or the cast is over. */
    void fall() {
        if (!level().isClientSide() && aloft()) {
            entityData.set(DATA_ALOFT, false);
            WaterSurface.clear(level(), getId());
        }
    }

    /** Whether the float is still on the rod, the rod swinging back. */
    public boolean winding() {
        return state() == TackleState.WIND_UP;
    }

    /** The ticks of a plain swing back, before any charge. */
    public int baseWindUp() {
        return pole ? Cast.POLE_WIND_UP : Cast.REEL_WIND_UP;
    }

    /** How fast the float leaves against vanilla's cast. */
    public double castScale() {
        return pole ? Cast.POLE_CAST : spoon ? Cast.REEL_CAST * Cast.SPOON_CAST : Cast.REEL_CAST;
    }

    /** Ticks the cast is held back past its own swing: its charge (the server's; a client works out its own). */
    public int charge() {
        return Math.max(0, Math.min(windUp, tickCount) - baseWindUp());
    }

    /** The tick of this entity the flight began on this side, -1 while it is on the rod. */
    public int launchTick() {
        return level().isClientSide() ? track.launchTick : flight == null ? -1 : tickCount - flight.age();
    }

    /** The cast's flight; null on the rod. */
    @Nullable
    public CastFlight flight() {
        return flight;
    }

    CompoundTag launchTag() {
        return entityData.get(DATA_LAUNCH);
    }

    /** What is coming to the bait or on the line; the server's. */
    public Catch onLine() {
        return onLine;
    }

    /** Whether the angler is reeling in (on their own client at once). */
    public boolean reeling() {
        return level().isClientSide() ? reelTicks > 0 || flag(REELING) : reelShare() > 0.0F;
    }

    /**
     * How much of the reel's pull comes in this tick: all of it while use is held; in tracked hands only the turning's share, or what a
     * raised pole pulls at its fish. The server's.
     */
    public float reelShare() {
        if (hands.active()) {
            return pole ? state == TackleState.FIGHT ? poleStrain() : 0.0F
                    : state.empty() || state == TackleState.FIGHT ? hands.share() : 0.0F;
        }
        return reelTicks > 0 ? 1.0F : 0.0F;
    }

    boolean flag(byte flag) {
        return (entityData.get(DATA_FLAGS) & flag) != 0;
    }

    void setFlags(byte flags) {
        entityData.set(DATA_FLAGS, flags);
    }

    void setSide(int side, float progress) {
        entityData.set(DATA_SIDE, (byte) (side * (1 + Math.round(Clamp.clamp(progress, 0.0F, 1.0F) * 100.0F))));
    }

    /**
     * The way the hooked fish runs across the line, round the angler: 1 to their right, -1 to their left, 0 when it does not.
     */
    public int sidePull() {
        return Integer.signum(entityData.get(DATA_SIDE));
    }

    /** How far the angler's sweep of the rod has turned the fish's run across the line, 0 to 1. */
    public float sideProgress() {
        int value = Math.abs(entityData.get(DATA_SIDE));
        return value == 0 ? 0.0F : (value - 1) / 100.0F;
    }

    void setTension(float tension) {
        entityData.set(DATA_TENSION, tension);
    }

    void setTilt(float tilt) {
        entityData.set(DATA_TILT, tilt);
    }

    /** The tackle's own chance, for its states. */
    RandomSource randomSource() {
        return random;
    }

    /** Whether the float is on (or pulled under) the water. */
    public boolean onWater() {
        return floats && state().onWater();
    }

    /** Blocks the hook hangs under the float. */
    public double depth() {
        return entityData.get(DATA_DEPTH);
    }

    /** Where the hook hangs: under the float, at its depth. */
    public Vec3 hookPoint() {
        return position().add(0.0D, -depth(), 0.0D);
    }

    /** The line's tension, 0 slack to 1 at its top, as the server last set it. */
    public float tension() {
        return entityData.get(DATA_TENSION);
    }

    /** How far the float leans toward the line, 0 upright to 1. */
    public float tilt() {
        return entityData.get(DATA_TILT);
    }

    public boolean running() {
        return flag(RUNNING);
    }

    public boolean locked() {
        return flag(LOCKED);
    }

    public boolean slipping() {
        return flag(SLIPPING);
    }

    public boolean tearing() {
        return flag(TEARING);
    }

    /** Whether the tired fish is at the top, thrashing: one more turn lifts it. */
    public boolean surfaced() {
        return flag(SURFACED);
    }

    /** Whether the fish has the hook in its mouth: the leader runs from the float to it. */
    public boolean holds() {
        return flag(HOLDS);
    }

    /** Whether the catch hangs for the angler's tracked hand (VR) to take it: no hand of the game's comes for it meanwhile. */
    public boolean waits() {
        return state() == TackleState.LIFT && flag(WAITS);
    }

    /** The catch on the hook, shown at the surface and on the way out; empty before. */
    public ItemStack caught() {
        return entityData.get(DATA_CATCH);
    }

    /** The catch's weight as a share of its kind's largest, 0 for what is no fish. */
    public float size() {
        return entityData.get(DATA_SIZE);
    }

    /** Ticks the catch hangs to be looked at before the hand takes it: longer for a trophy. */
    public int hang() {
        return Catch.HANG + (size() >= Catch.TROPHY_SHARE ? Catch.TROPHY_HANG : 0);
    }

    /** The weight of the fish coming or hooked, pounds; 0 for none. */
    public float fishWeight() {
        return entityData.get(DATA_WEIGHT);
    }

    /** How big the fish at the hook is drawn, by its weight. */
    public float fishScale() {
        return entityData.get(DATA_FISH_SCALE);
    }

    /** The live fish coming to, at or on the hook; null when none is. */
    @Nullable
    public Entity fish() {
        int id = fishId();
        return id < 0 ? null : level().getEntity(id);
    }

    public int fishId() {
        return entityData.get(DATA_FISH);
    }

    // ---- A use of the rod (both sides) ----

    /**
     * A use of the rod while this tackle is out, a click or one of the game's repeats of a held use. True when it is taken here (a
     * turn of the reel, a strike); false when the rod takes the tackle back at once (on the rod, in the air, on land, a bare hook).
     */
    public boolean use(Player player) {
        if (hands.active()) {
            // Hands have the line: no button reels, strikes or takes it back.
            return true;
        }
        TackleState now = state();
        boolean fresh = tickCount - lastUse > REEL_HOLD;
        lastUse = tickCount;
        if (now == TackleState.LIFT && !level().isClientSide() && fresh) {
            // The catch still hanging for a hand that is gone now is taken by a press, not by the button still held from reeling.
            take(false);
        }
        if (now == TackleState.HIT) {
            // A held button never hooks a spoon's fish: only a fresh click does, sent on its own ({@link #strikeSpoon}).
            return true;
        }
        if (now.empty() || now == TackleState.FIGHT) {
            reelTicks = REEL_HOLD;
            return true;
        }
        if (now.biting()) {
            // A fish at the bait is hooked by a pull whenever it comes: while it nibbles as while it takes.
            return level().isClientSide() || onLine.strike(player);
        }
        return now == TackleState.LIFT;
    }

    /** A fresh click while a fish has the spoon: the strike. Server only; nothing at any other moment. */
    public void strikeSpoon(Player player) {
        if (state == TackleState.HIT && !hands.active()) {
            onLine.strike(player);
        }
    }

    /** Whether tracked hands struck a moment before this bite, which is struck by that now. */
    boolean struckEarly() {
        Player holder = angler();
        if (holder == null || !hands.takeStrike()) {
            return false;
        }
        strikeByHand(holder);
        return true;
    }

    /**
     * What went wrong, or why: a mouse player is told the first time, one with tracked hands always, for there it is harder to
     * see. True when told now.
     */
    boolean tell(String hint) {
        return hands.active() ? Hints.say(angler(), hint) : Hints.tell(angler(), hint);
    }

    /** A fish that tracked hands had at the bait or on the line got away: while the mod is developed the log says how. */
    void lost(String why) {
        if (FMLLoader.getCurrent().isProduction() || !hands.worked()) {
            return;
        }
        FishFight fight = onLine.fight();
        HandsOnFishing.LOGGER.info("Fish lost: {}; {} for {} ticks, tension {}, crank at most {} in the last second{}", why, state, stateTicks,
                String.format(Locale.ROOT, "%.2f", tension()), String.format(Locale.ROOT, "%.2f", hands.lately()),
                fight == null ? "" : String.format(Locale.ROOT, ", hooked %d ticks ago, slack for %d, tear %.2f, stamina %.2f, power %d",
                        onLine.fightTicks(), fight.slackTicks(), fight.tear(), fight.stamina(), fight.power()));
    }

    /** The rod in tracked hands was lifted with something at the bait: the strike. Server only. */
    void strikeByHand(Player player) {
        if (state.biting() && !onLine.strike(player) && state != TackleState.HIT) {
            // Nothing to hook after all: the line comes in, as after a click.
            retrieve();
        }
    }

    /**
     * The catch hanging out of the water is taken off the hook: {@code byHand} by the hand closed on it, which may then let it go,
     * else by a use. False when none hangs for a hand to take. Server only.
     */
    boolean take(boolean byHand) {
        return state == TackleState.LIFT && ((FightStates.Lift) behaviour(TackleState.LIFT)).take(this, byHand);
    }

    /** The rod was lifted over a tired catch at the surface: it comes out, as when it is reeled there. Server only. */
    boolean hoist() {
        return state == TackleState.FIGHT && ((FightStates.Fight) behaviour(TackleState.FIGHT)).hoist();
    }

    /**
     * Whether the crank, turned by hand a while, brings in a line that nothing holds: a float on land, a bare hook. Then the cast is
     * over.
     */
    boolean crankedIn() {
        if (Math.min(hands.turned(), stateTicks) < HandRules.BRINGS_IN) {
            return false;
        }
        lineOut();
        return true;
    }

    /** The rod takes the tackle back: the line comes in at once. Server only. */
    public void retrieve() {
        Player holder = angler();
        if (holder != null) {
            level().playSound(null, holder.getX(), holder.getY(), holder.getZ(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.NEUTRAL, 1.0F,
                    0.4F / (random.nextFloat() * 0.4F + 0.8F));
        }
        discard();
    }

    /** The empty float came in to the angler under their held button: the line is out of the water. */
    void lineOut() {
        guard();
        retrieve();
    }

    /** The cast ends of itself: the button the angler may still hold casts nothing until it is let go. */
    void guard() {
        if (!hands.active()) {
            Player holder = angler();
            if (holder != null) {
                CastGuard.block(holder);
            }
            level().broadcastEntityEvent(this, GUARD_EVENT);
        }
    }

    /**
     * A fish got away with the bait: with none left on the hook the line comes in, for a bare hook would lie there unseen for three
     * times as long. The angler is told, after what went wrong when that was just said ({@code told}).
     */
    void baitTaken(Player holder, boolean told) {
        ItemStack fishing = AnglerLink.rodOf(this, holder);
        if (!Landing.useBait(holder, fishing, random)) {
            return;
        }
        // The next cast baits the hook from the off hand, but for a rod held in it.
        boolean more = castHand == InteractionHand.OFF_HAND || Tackle.isBait(holder.getOffhandItem());
        Hints.message(holder, Component.translatable("message." + HandsOnFishing.MOD_ID + (more ? ".bait_taken" : ".bait_taken.none")),
                told ? Hints.READ : 0);
        lineOut();
    }

    // ---- The server's tick ----

    @Override
    public void tick() {
        if (level().isClientSide()) {
            if (reelTicks > 0) {
                reelTicks--;
            }
            track.tick(this);
            return;
        }
        if (!AnglerLink.keeps(this, angler()) || getY() < level().getMinY() - 64) {
            if (!isRemoved()) {
                discard();
            }
            return;
        }
        stateTicks++;
        behaviour(state).tick(this);
        if (!isRemoved()) {
            if (reelTicks > 0) {
                reelTicks--;
            }
            hands.tick();
            Vec3 tip = rodTip();
            boolean told = tip != null && (pole || !state.fighting() && state != TackleState.FLIGHT);
            entityData.set(DATA_LINE, told ? Math.round(lineLength(tip) * 32.0D) / 32.0F : 0.0F);
            byte flags = entityData.get(DATA_FLAGS);
            byte reeling = (byte) (reeling() ? REELING : 0);
            if ((flags & REELING) != reeling) {
                setFlags((byte) (flags & ~REELING | reeling));
            }
        }
    }

    /** Leaves the state the tackle is in for {@code next}: its exit, the sync and the clients' event, then its enter. */
    public void to(TackleState next) {
        if (onLine.fish != null && next != TackleState.APPROACH && next != TackleState.NIBBLE && next != TackleState.TAKE
                && next != TackleState.FIGHT && next != TackleState.LIFT && next != TackleState.CHASE && next != TackleState.HIT) {
            // Whatever ends the fish's part lets it go.
            onLine.letGo(0.25D);
        }
        behaviour(state).exit(this);
        if (next == TackleState.FLIGHT || state == TackleState.FIGHT || state == TackleState.TAKE || state == TackleState.HIT) {
            // A fish took line: how much is out is seen anew.
            lineOut = Double.NaN;
        }
        state = next;
        stateTicks = 0;
        entityData.set(DATA_STATE, (byte) next.ordinal());
        level().broadcastEntityEvent(this, (byte) (STATE_EVENT + next.ordinal()));
        behaviour(next).enter(this);
    }

    private TackleState.Behaviour behaviour(TackleState of) {
        return behaviours.get(of);
    }

    /** Where the line runs to from the water: a pole's tip, a reel's angler; null without an angler. */
    @Nullable
    Vec3 lineAnchor() {
        Player holder = angler();
        return holder == null ? null : pole ? poleTip(holder) : reelTip(holder);
    }

    /** Where a reel's line pulls to: the rod's tip in a tracked hand, else the angler. */
    Vec3 reelTip(Player holder) {
        Vec3 tip = rodTip();
        return tip == null ? holder.position() : tip;
    }

    /** The tip of the rod in the angler's tracked hand (VR), in the world; null when none is told of. The server's. */
    @Nullable
    Vec3 rodTip() {
        Vec3 tip = hands.tip();
        Player holder = tip == null ? null : angler();
        return holder == null ? null : holder.getEyePosition().add(tip);
    }

    /** How long a pole's line is: as it was cast. */
    double poleLine() {
        return flight != null && flight.launch().tether() != null ? flight.launch().line()
                : hands.worked() ? Cast.HAND_POLE_LINE : Cast.POLE_LINE;
    }

    /** Blocks of line out from a rod in a tracked hand, for its drawing; 0 when none is told of. */
    public float handLine() {
        return entityData.get(DATA_LINE);
    }

    /** Blocks of line between {@code tip}, in a tracked hand, and the float: a pole's own length, a reel's as much as is out. */
    double lineLength(Vec3 tip) {
        if (pole) {
            return poleLine();
        }
        if (Double.isNaN(lineOut)) {
            lineOut = position().distanceTo(tip) + LANDS_SLACK;
        }
        return lineOut;
    }

    /** The crank takes in the line that brings the float {@code blocks} nearer over the water, what is slack of it twice as fast. */
    void takeIn(Vec3 tip, double blocks) {
        double slack = Math.max(0.0D, lineLength(tip) - position().distanceTo(tip));
        double loose = Math.min(slack, blocks * 2.0D);
        Vec3 out = position().subtract(tip);
        double slant = out.length() < 1.0E-3D ? 1.0D : out.horizontalDistance() / out.length();
        lineOut = Math.max(LEAST_LINE, lineOut - loose - Math.max(0.0D, blocks - loose * 0.5D) * slant);
    }

    /** What a pole raised by a tracked hand pulls at its fish: nothing while the line has slack, all as the tip has gone {@link #GIVES} on. */
    float poleStrain() {
        Vec3 tip = rodTip();
        if (tip == null) {
            return 0.0F;
        }
        float strain = (float) Clamp.clamp((onLine.catchAt().distanceTo(tip) - poleLine() - depth()) / GIVES, 0.0D, 1.0D);
        return strain < CrankTurn.LEAST_SHARE ? 0.0F : strain;
    }

    /** Whether the rod in a tracked hand is up: its tip over the angler's eyes. */
    boolean rodRaised() {
        Vec3 tip = hands.tip();
        return tip != null && tip.y >= RAISED;
    }

    /** Whether a rod raised in a tracked hand has its float, and its {@code tip}, over the angler's own ground: at the hand. */
    boolean toHand(Vec3 tip) {
        Player holder = angler();
        return holder != null && rodRaised() && tip.subtract(holder.position()).horizontalDistance() <= COMES_TO_HAND
                && position().subtract(holder.position()).horizontalDistance() <= COMES_TO_HAND;
    }

    /**
     * The line, straight, lifts the float (or the hook) off the water, tip up or the bank before it: it hangs on it from now. With
     * something at the bait that is the strike.
     */
    void liftedOut(Vec3 tip) {
        Player holder = angler();
        if (state.biting() && holder != null) {
            strikeByHand(holder);
            return;
        }
        if (state == TackleState.APPROACH || state == TackleState.CHASE) {
            lost("the line was lifted out before it bit");
            tell(Hints.EARLY);
        }
        Vec3 toward = tip.subtract(position()).multiply(1.0D, 0.0D, 1.0D);
        toward = toward.lengthSqr() < 1.0E-4D ? Vec3.ZERO : toward.normalize();
        setDeltaMovement(toward.scale(0.1D).add(0.0D, 0.25D, 0.0D));
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.12F, 1.6F);
        to(TackleState.GROUND);
    }

    /**
     * Where a pole's tip is taken to be for {@code holder}: ahead of where they look. In a tracked hand it is where that has it; not
     * told of for a moment, the pole is held out toward the float, as an angler with a mouse looks at theirs.
     */
    Vec3 poleTip(Player holder) {
        Vec3 tip = rodTip();
        if (tip != null) {
            return tip;
        }
        Vec3 out = position().subtract(holder.position());
        if (!hands.worked() || out.horizontalDistanceSqr() < 1.0E-4D) {
            return Cast.poleTip(holder);
        }
        return Cast.poleTip(holder, (float) (Mth.atan2(-out.x, out.z) * Mth.RAD_TO_DEG));
    }

    // ---- For the tests ----

    /** The nibbles still to come. */
    public int nibblesLeft() {
        return ((BiteStates.Nibble) behaviour(TackleState.NIBBLE)).left;
    }

    /** Ticks left of the strike window. */
    public int takeTicksLeft() {
        return ((BiteStates.Take) behaviour(TackleState.TAKE)).left;
    }

    /** Ticks left of a spoon's hit before the fish lets go. */
    public int hitTicksLeft() {
        return ((SpoonStates.Hit) behaviour(TackleState.HIT)).left;
    }

    /** Ticks the catch has hung out of the water so far. */
    public int liftTicks() {
        return ((FightStates.Lift) behaviour(TackleState.LIFT)).ticks();
    }

    // ---- Entity plumbing ----

    /**
     * The server's place each tick: kept as the target a client glides to, never jumped to. 1.21.11: positions from the server go
     * through an interpolation handler; ours hands them to the track.
     */
    @Override
    protected net.minecraft.world.entity.InterpolationHandler createInterpolationHandler() {
        return new net.minecraft.world.entity.InterpolationHandler() {
            @Nullable
            @Override
            public net.minecraft.core.PositionAndRotation target() {
                return null;
            }

            @Override
            public boolean interpolateTo(@Nullable net.minecraft.world.entity.PositionPath position, float yRot, float xRot,
                    boolean hasRotation) {
                if (position != null) {
                    Vec3 end = position.endPosition();
                    track.target(end.x, end.y, end.z);
                }
                if (hasRotation) {
                    setRot(yRot, xRot);
                }
                return false;
            }

            @Override
            public void interpolate() {
            }

            @Override
            public void applyPredictedMovement(Vec3 delta) {
            }

            @Override
            public boolean hasActiveInterpolation() {
                return false;
            }

            @Override
            public void cancel() {
            }
        };
    }

    @Override
    public boolean hurtServer(net.minecraft.server.level.ServerLevel level, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    public void lerpMotion(Vec3 motion) {
        // The client never moves the tackle by a speed.
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        entityData.define(DATA_STATE, (byte) TackleState.WIND_UP.ordinal());
        entityData.define(DATA_LAUNCH, new CompoundTag());
        entityData.define(DATA_FLAGS, (byte) 0);
        entityData.define(DATA_TENSION, 0.0F);
        entityData.define(DATA_TILT, 0.0F);
        entityData.define(DATA_CATCH, ItemStack.EMPTY);
        entityData.define(DATA_SIZE, 0.0F);
        entityData.define(DATA_FISH, -1);
        entityData.define(DATA_WEIGHT, 0.0F);
        entityData.define(DATA_FISH_SCALE, 1.0F);
        entityData.define(DATA_DEPTH, (float) MIN_DEPTH);
        entityData.define(DATA_SIDE, (byte) 0);
        entityData.define(DATA_ALOFT, false);
        entityData.define(DATA_LINE, 0.0F);
    }

    /** The angler, the rod as cast, the state and, once cast, the curve and how far along it: a client seeing it late joins in. */
    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(anglerEntity);
        buffer.writeUUID(anglerId == null ? new UUID(0L, 0L) : anglerId);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, rod);
        buffer.writeByte(state.ordinal());
        buffer.writeVarInt(tickCount);
        buffer.writeNbt(flight == null ? new CompoundTag() : flight.launch().write());
        buffer.writeVarInt(flight == null ? 0 : flight.age());
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        anglerEntity = buffer.readVarInt();
        UUID id = buffer.readUUID();
        anglerId = id.getMostSignificantBits() == 0L && id.getLeastSignificantBits() == 0L ? null : id;
        readRod(ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer));
        TackleState shown = TackleState.byId(buffer.readByte());
        entityData.set(DATA_STATE, (byte) shown.ordinal());
        tickCount = buffer.readVarInt();
        CompoundTag tag = buffer.readNbt();
        int flown = buffer.readVarInt();
        CastFlight.Launch launch = tag == null ? null : CastFlight.Launch.read(tag);
        if (launch != null) {
            // Seen mid-cast: the same curve, as far as the server has flown it.
            entityData.set(DATA_LAUNCH, tag);
            flight = new CastFlight(launch);
            flight.advanceTo(flown);
            track.joined(tickCount, flown, shown != TackleState.FLIGHT);
        }
        if (anglerId != null) {
            // The loader adds an entity to a client's world before it reads this: only now is the angler known.
            AnglerLink.link(this, anglerId);
        }
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (anglerId != null) {
            AnglerLink.link(this, anglerId);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        AnglerLink.unlink(this, anglerId);
        super.onRemovedFromLevel();
    }

    /**
     * Whatever ends the cast (a retrieve, the angler gone) lets the fish on the way or on the hook go. A catch out of the water already
     * is the angler's: it is landed, once ({@link Landing#land}). A chunk that unloads does not come here.
     */
    @Override
    public void remove(RemovalReason reason) {
        Player lands = !level().isClientSide() && reason.shouldDestroy() && state == TackleState.LIFT ? angler() : null;
        if (lands != null && !landed) {
            Landing.land(this, lands, ((FightStates.Lift) behaviour(TackleState.LIFT)).takenByHand());
            return;
        }
        if (!level().isClientSide()) {
            WaterSurface.clear(level(), getId());
        }
        if (!level().isClientSide() && onLine != null && onLine.fish != null) {
            onLine.fish.release(position(), 0.3D, angler(), fishScale());
            onLine.fish = null;
        }
        Player holder = angler();
        if (!level().isClientSide() && reason.shouldDestroy() && holder != null) {
            // The time the line was out: the pace of the fishing, for /angler query.
            AnglerProgress.of(holder).addFishingTicks(tickCount);
        }
        super.remove(reason);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == GUARD_EVENT) {
            Player holder = angler();
            if (holder != null) {
                CastGuard.block(holder);
            }
        }
        cues.accept(this, id);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 4096.0D;
    }

    @Override
    public boolean canTeleport(Level from, Level to) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        // Never saved: the cast ends with the world.
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
    }
}
