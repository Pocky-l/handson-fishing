package com.pockyl.handson_fishing.tackle;

import com.pockyl.handson_fishing.port.Clamp;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

/**
 * A hooked fish, as the server plays it. It has stamina, spent by the angler's pulls and by its own runs; while it lasts it runs
 * (pulls away hard), rests and shakes its head, each weaker as it tires, and once it is spent it gives in. A hooked fish is never
 * lost: the angler brings it in by pumping. Reeling builds the line's tension, the faster the bigger and fresher the fish (and
 * faster still while it runs, and in a jolt when it shakes its head); at the top the reel's drag slips and the line comes in no
 * more (cranking on, the drag gives line) until the angler lets go and the tension eases; let go, the line out holds. Pull, pull,
 * let go, pull again. A catch of power 0 (no fish: a boot, a book) is dead weight: no runs, no strain.
 * <p>
 * Two bad mistakes lose a fresh fish ({@link #escape()}): cranking on against the slipping drag until the hook tears out of its
 * mouth (sooner the bigger the fish, at once when it shakes its head meanwhile), and leaving the line slack for seconds, so a
 * head shake throws the hook. A tired fish, and a pumping angler, never lose it.
 */
public final class FishFight {
    /** Tension at which the drag slips: the line comes in no more while reeling goes on. */
    public static final float SLIP = 1.0F;
    /** Tension the line must ease to, use let go, before the reel bites again after a slip. */
    public static final float GRIP = 0.45F;
    /** Tension lost each tick use is let go. */
    public static final float EASE = 0.08F;
    /** Ticks a fresh fish of each power can be reeled before the drag slips, on a plain rod and reel; power 0 never strains. */
    private static final int[] PULL_TICKS = {0, 80, 55, 40, 30, 24, 20};
    /** Ticks of reeling at half tension that spend a fish of each power, on a plain rod. */
    private static final int[] STAMINA_TICKS = {0, 90, 130, 190, 260, 340, 420};
    /** A run strains the line this many times faster. */
    private static final float RUN_STRAIN = 3.0F;
    /** A spent fish strains the line this many times slower than a fresh one. */
    private static final float TIRED_EASE = 1.6F;
    /** Stamina a run spends at full length, and the least stamina a fish still runs with. */
    private static final float RUN_COST = 0.08F;
    private static final float RUN_FROM = 0.15F;
    /** Ticks a head shake lasts at the least, and the gap between two (a fresh fish; a tiring one shakes less often). */
    static final int SHAKE_MIN = 4;
    private static final int SHAKE_GAP_MIN = 14;
    private static final int SHAKE_GAP_SPREAD = 26;
    /** Ticks of cranking against the slipping drag that tear the hook out of a fish of power 0, less per power. */
    private static final int FORCE_TICKS = 48;
    private static final int FORCE_PER_POWER = 4;
    /** Tear a head shake adds while the drag slips; the tear healed each tick it does not. */
    private static final float FORCE_SHAKE = 0.35F;
    private static final float FORCE_HEAL = 1.0F / 60.0F;
    /** From this tear the line sings out a warning. */
    public static final float FORCE_WARN = 0.4F;
    /** Ticks the line may lie slack (use let go, the fish not running) before a head shake can throw the hook; the chance then. */
    public static final int SLACK_GRACE = 60;
    private static final float SLACK_THROW = 0.3F;
    private static final float SLACK_THROW_MAX = 0.85F;
    private static final float SLACK_THROW_RISE = 120.0F;
    /** Share of the runs after the first bolt that go across the line, to one side. */
    static final float SIDE_CHANCE = 0.45F;
    /**
     * Degrees the angler sweeps the rod against a run across to turn the fish: by power. Each tick counts at most
     * {@link #SIDE_STEP} (a flick does not do it at once); a sweep back with the fish takes back half of what it gives.
     */
    private static final float SIDE_PULL = 30.0F;
    private static final float SIDE_PULL_PER_POWER = 4.0F;
    static final float SIDE_STEP = 6.0F;
    private static final float SIDE_GIVE = 0.5F;
    /** A run across lasts at least this long, ticks, by power: time to see it and answer. */
    private static final int SIDE_LEAST = 40;
    private static final int SIDE_LEAST_PER_POWER = 4;
    /** Stamina a fish turned from its run across loses, spread over the sweep. */
    private static final float SIDE_TURN_COST = 0.22F;

    /** How a fish got away: the hook torn out by force, or thrown off a slack line. */
    public enum Escape {
        TORN,
        THROWN
    }

    private final int power;
    private final int strength;
    private final float drag;
    private final boolean pole;
    /** The rod's comfort: how much faster the line eases let go, and how much sooner the reel bites again. */
    private final float ease;
    private final float grip;
    /** 1 fresh, 0 spent: a spent fish is tired and gives in. */
    private float stamina = 1.0F;
    /** How many times longer this fish takes to tire than its power says. */
    private float staminaScale = 1.0F;
    /** How many times sooner a slack line lets it throw the hook, and how many times faster forcing the reel tears it out. */
    private float slackScale = 1.0F;
    private float tearScale = 1.0F;
    /** It cannot get away at all. */
    private boolean held;
    private boolean running;
    private boolean locked;
    private boolean reeling;
    private int phaseTicks;
    private int shakeTicks;
    private int nextShake;
    private boolean shookNow;
    private float tear;
    private int slackTicks;
    /** Ticks in which it cannot get away yet, and whether the line is held straight without reeling. */
    private int safe;
    private boolean taut;
    @Nullable
    private Escape escape;
    private float tension = 0.5F;
    /** A run across the line: -1 or 1 (the way the fish goes round the angler, 1 to the angler's right), 0 for none. */
    private int side;
    private int sideTicks;
    /** How far the angler has swept the rod against it, 0 to 1 (turned). */
    private float sideProgress;
    /** Degrees swept against the run this tick (negative: with it), told by {@link #pull}. */
    private float pullNow;
    private boolean turnedNow;
    private boolean sideBegan;

    /** {@code drag}: how much longer the rod's reel lets a pull last (1 for a plain reel). */
    public FishFight(int power, int strength, float drag, boolean pole, RandomSource random) {
        this(power, strength, drag, 1.0F, 0.0F, pole, random);
    }

    /** {@code ease}: how many times faster the line eases let go; {@code grip}: how much higher the tension the reel bites at again. */
    public FishFight(int power, int strength, float drag, float ease, float grip, boolean pole, RandomSource random) {
        this.ease = ease;
        this.grip = grip;
        this.power = power;
        this.strength = strength;
        this.drag = drag;
        this.pole = pole;
        if (power > 0) {
            // Any fish bolts the moment it feels the hook: a small one darts, a big one runs.
            startRun(random);
            nextShake = phaseTicks + 6 + random.nextInt(10);
        } else {
            stamina = 0.0F;
        }
    }

    /**
     * This fish takes {@code scale} times as long to tire as its power says: below 1 it is easier to reel in (what another mod's
     * hats and potions give the angler).
     */
    public FishFight tiring(float scale) {
        staminaScale = Math.max(0.1F, scale);
        return this;
    }

    /**
     * How this fish gets away, against the plain rules: a slack line lets it throw the hook {@code slack} times sooner, forcing the
     * reel against the slipping drag tears the hook out {@code tearing} times faster, and {@code never} keeps it on whatever the
     * angler does (what another mod's hats give the angler).
     */
    public FishFight escaping(float slack, float tearing, boolean never) {
        slackScale = Math.max(0.1F, slack);
        tearScale = Math.max(0.1F, tearing);
        held = never;
        return this;
    }

    /** For the next {@code ticks} nothing the angler does or leaves loses it, and none of that counts later. */
    public FishFight settling(int ticks) {
        safe = ticks;
        return this;
    }

    /** Whether the line is held straight by the rod itself (tracked hands): then it is not slack, reeled or not. Read by the next {@link #tick}. */
    public void taut(boolean straight) {
        taut = straight;
    }

    /** One tick of the fight; {@code reeling} while the angler holds use. */
    public void tick(boolean reeling, RandomSource random) {
        tick(reeling ? 1.0F : 0.0F, random);
    }

    /**
     * One tick of the fight, the reel turned by {@code turn} of a held use: 1 is held, 0 let go. Between them (a crank turned slowly by
     * hand) the line is strained and eased, the fish spent and the hook torn as by a button held that share of the time; for
     * all that asks only whether the angler reels, any turning does.
     */
    public void tick(float turn, RandomSource random) {
        boolean reeling = turn > 0.0F;
        shookNow = false;
        turnedNow = false;
        sideBegan = false;
        if (--phaseTicks <= 0 && power > 0) {
            if (running) {
                rest(random);
            } else if (stamina > RUN_FROM && random.nextFloat() < 0.35F + 0.15F * power) {
                startRun(random);
                if (random.nextFloat() < SIDE_CHANCE) {
                    beginSide(random.nextBoolean() ? 1 : -1);
                }
            } else {
                // It holds where it is a while longer, gathering itself.
                phaseTicks = 15 + random.nextInt(20);
            }
        }
        if (shakeTicks > 0) {
            shakeTicks--;
        } else if (power > 0 && !tired() && --nextShake <= 0) {
            // It shakes its head against the hook: the line jolts, the rod is snapped down, the reel stalls a beat.
            shakeTicks = SHAKE_MIN + random.nextInt(4);
            nextShake = Mth.ceil((SHAKE_GAP_MIN + random.nextInt(SHAKE_GAP_SPREAD)) * (2.0F - stamina));
            shookNow = true;
            float jolt = 0.1F + 0.03F * power;
            float jolted = Math.max(tension, 0.3F + jolt);
            tension = locked ? jolted : mix(turn, jolted, tension + jolt * 1.5F);
            if (locked && reeling) {
                // Cranked into a head shake at the line's top: the hook is wrenched.
                tear += FORCE_SHAKE * tearScale * turn;
            } else if (slackTicks * slackScale > SLACK_GRACE && random.nextFloat() < slackThrow()) {
                escape = Escape.THROWN;
            }
        }
        this.reeling = reeling;
        float reeled = locked ? tension : tension + strain();
        float eased = tension;
        if (turn < 1.0F) {
            float rest = running ? Math.min(0.8F, (0.4F + 0.06F * power) * (0.6F + 0.4F * stamina)) : 0.06F;
            if (running && side != 0) {
                // Let run across, it drags the line sideways through the water: the line stays near its top, less as it is turned.
                rest = Math.min(0.9F, rest + 0.15F * (1.0F - sideProgress));
            }
            eased = tension > rest ? Math.max(rest, tension - EASE * ease) : tension + (rest - tension) * 0.3F;
        }
        tension = mix(turn, eased, reeled);
        if (reeling && !locked) {
            // Pulled against, the fish spends itself; the harder the line, the sooner.
            spend(turn * (0.5F + tension) / staminaTicks() * (shaking() ? 2.0F : 1.0F));
        }
        if (reeling && tension >= SLIP) {
            // The line is at its top: the reel brings nothing in until use is let go and it eases.
            tension = SLIP;
            locked = power > 0;
        } else if (turn < 1.0F && locked && tension <= GRIP + grip) {
            locked = false;
        }
        boolean pulled = side() != 0 && pullNow > 0.0F;
        if (running && (side == 0 || pulled)) {
            // Free across the line the run costs it nothing: it swims where it likes, the rod's spring unused.
            spend(RUN_COST / runLength());
        }
        if (side() != 0) {
            sideTicks++;
            float needed = SIDE_PULL + SIDE_PULL_PER_POWER * power;
            float step = pullNow > 0.0F ? Math.min(pullNow, SIDE_STEP) : -Math.min(-pullNow, SIDE_STEP) * SIDE_GIVE;
            float before = sideProgress;
            sideProgress = Clamp.clamp(sideProgress + step / needed, 0.0F, 1.0F);
            if (sideProgress > before) {
                // The rod swept over against it turns its head: it spends itself on the bend.
                spend(SIDE_TURN_COST * (sideProgress - before));
            }
            if (sideProgress >= 1.0F) {
                turnedNow = true;
                rest(random);
            }
        }
        pullNow = 0.0F;
        float forced = power > 0 && locked ? tear + tearScale / Math.max(12, FORCE_TICKS - FORCE_PER_POWER * power)
                : Math.max(0.0F, tear - FORCE_HEAL);
        tear = mix(turn, Math.max(0.0F, tear - FORCE_HEAL), forced);
        if (safe > 0) {
            safe--;
            tear = 0.0F;
            slackTicks = 0;
            escape = null;
        }
        if (reeling || taut) {
            slackTicks = 0;
        } else if (!running && safe == 0) {
            slackTicks++;
        }
        if (tired() || held) {
            // A spent fish has no fight left to get free with.
            tear = Math.min(tear, FORCE_WARN * 0.9F);
            escape = null;
        } else if (tear >= 1.0F && escape == null) {
            escape = Escape.TORN;
        }
    }

    /** What {@code turn} of a held use makes of what comes let go and what comes reeled: at either end exactly that. */
    private static float mix(float turn, float letGo, float reeled) {
        return turn >= 1.0F ? reeled : turn <= 0.0F ? letGo : letGo + (reeled - letGo) * turn;
    }

    /** The chance a head shake throws the hook off a line left slack this long. */
    private float slackThrow() {
        return Math.min(SLACK_THROW_MAX, SLACK_THROW + (slackTicks * slackScale - SLACK_GRACE) / SLACK_THROW_RISE);
    }

    /** For the tests: the fish gets away on the next tick. */
    public void escapeNow(Escape how) {
        escape = how;
    }

    /** How the fish got away this fight, or null while it is on. */
    @Nullable
    public Escape escape() {
        return escape;
    }

    /** How near the hook is to tearing out, 0 to 1. */
    public float tear() {
        return tear;
    }

    /** Ticks the line has lain slack. */
    public int slackTicks() {
        return slackTicks;
    }

    /** Ticks of reeling at half tension that spend this fish on this rod: a stronger rod tires it sooner. */
    private float staminaTicks() {
        return STAMINA_TICKS[Math.min(power, STAMINA_TICKS.length - 1)] * staminaScale / (1.0F + 0.15F * Math.max(0, strength - 2));
    }

    private float runLength() {
        return 12 + 5 * power;
    }

    private void spend(float amount) {
        stamina = Math.max(0.0F, stamina - amount);
    }

    /** The tension a tick of reeling adds: one over the ticks a pull lasts against this fish. */
    float strain() {
        if (power <= 0) {
            return 0.0F;
        }
        float ticks = PULL_TICKS[Math.min(power, PULL_TICKS.length - 1)] * drag * (1.0F + 0.2F * Math.max(0, strength - 2));
        ticks *= 1.0F + (TIRED_EASE - 1.0F) * (1.0F - stamina);
        if (running) {
            ticks /= RUN_STRAIN;
        }
        return 1.0F / ticks;
    }

    /** How much of the reel's pull brings the fish in: all of it for a small fish, about half for one far stronger than the rod. */
    public double gain() {
        if (power <= 0) {
            return 0.8D;
        }
        return Clamp.clamp((strength + 2.0D) / (power + 2.0D), 0.45D, 1.0D);
    }

    /**
     * How hard the fish swims away between its runs, as a share of the reel's pull: it always fights, the bigger and the fresher
     * the harder, and a spent fish still pulls half as hard. Less than {@link #gain()}, so steady reeling always gains on it.
     */
    public double resist() {
        if (power <= 0) {
            return 0.0D;
        }
        double share = (0.2D + 0.06D * power) * (0.5D + 0.5D * stamina);
        return share * gain();
    }

    /** The run ends: it holds where it is a while, gathering itself. */
    private void rest(RandomSource random) {
        running = false;
        side = 0;
        sideProgress = 0.0F;
        phaseTicks = pole ? 15 + random.nextInt(16) : 25 + random.nextInt(26);
    }

    /** The run just begun goes across the line to {@code way}. */
    private void beginSide(int way) {
        side = way;
        sideTicks = 0;
        sideProgress = 0.0F;
        sideBegan = true;
        phaseTicks = Math.max(phaseTicks, SIDE_LEAST + SIDE_LEAST_PER_POWER * power);
    }

    /**
     * The angler's own sweep of the rod this tick, degrees against the run across (negative: with it); read by the next
     * {@link #tick}.
     */
    public void pull(float degrees) {
        pullNow = degrees;
    }

    /** The run across the line: -1 or 1, the way it goes round the angler (1 to their right), or 0. */
    public int side() {
        return running ? side : 0;
    }

    /** How far the run across is turned by the angler's sweep, 0 to 1. */
    public float sideProgress() {
        return side() != 0 ? sideProgress : 0.0F;
    }

    /** Ticks since the run across began. */
    public int sideTicks() {
        return side() != 0 ? sideTicks : 0;
    }

    /** Whether a run across began this tick. */
    public boolean sideBegan() {
        return sideBegan;
    }

    /** Whether the fish was turned from its run across this tick: the rod held over against it long enough. */
    public boolean turnedNow() {
        return turnedNow;
    }

    /** A run across the line now, to {@code way} (the tests). */
    public void sideRunNow(int way, RandomSource random) {
        stamina = Math.max(stamina, 0.5F);
        startRun(random);
        phaseTicks = Math.max(phaseTicks, 200);
        beginSide(way);
    }

    private void startRun(RandomSource random) {
        running = true;
        side = 0;
        sideProgress = 0.0F;
        // A tiring fish runs shorter.
        float length = runLength() * (0.75F + random.nextFloat() * 0.5F) * (0.5F + 0.5F * stamina);
        phaseTicks = Mth.ceil(pole ? length * 0.6F : length);
    }

    /** The run ends early: the fish turned at the end of the line or at the bank. */
    public void endRun() {
        if (running) {
            phaseTicks = 0;
            side = 0;
        }
    }

    /** Blocks a tick the fish swims while it runs. */
    public double runSpeed() {
        double speed = (0.05D + 0.025D * power) * (0.6D + 0.4D * stamina);
        return pole ? speed * 0.6D : speed;
    }

    public boolean running() {
        return running;
    }

    /**
     * Whether the drag slips: the line is at its top and the angler keeps cranking, so the reel gives line instead of taking it.
     * Let go, it slips no more: the line out holds the fish.
     */
    public boolean slipping() {
        return locked && reeling;
    }

    /** Whether the line is still too taut for the reel to bite: from the top of a pull until use is let go and it eases. */
    public boolean locked() {
        return locked;
    }

    /** Spent: it runs and shakes no more, comes up and gives in. */
    public boolean tired() {
        return stamina <= 0.0F;
    }

    public float stamina() {
        return stamina;
    }

    /** Whether it is shaking its head this tick: the reel stalls, the fish whips about. */
    public boolean shaking() {
        return shakeTicks > 0;
    }

    /** Whether a head shake began this tick (the clients' jolt). */
    public boolean shookNow() {
        return shookNow;
    }

    public float tension() {
        return tension;
    }

    public int power() {
        return power;
    }

    public int strength() {
        return strength;
    }

    /** The fish stops and rests a while (the tests: every fish bolts at the strike). */
    public void restNow() {
        running = false;
        side = 0;
        phaseTicks = 200;
    }

    /** A run now: the fish was struck (a hit never hurts a hooked fish, it runs), and the tests. */
    public void runNow(RandomSource random) {
        stamina = Math.max(stamina, 0.5F);
        startRun(random);
        phaseTicks = Math.max(phaseTicks, 200);
    }
}
