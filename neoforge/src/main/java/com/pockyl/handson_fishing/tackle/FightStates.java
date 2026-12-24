package com.pockyl.handson_fishing.tackle;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.Config;
import com.pockyl.handson_fishing.angler.Hints;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.port.Clamp;
import com.pockyl.handson_fishing.rod.TackleStats;

/**
 * The catch on the line: the fight in the water (runs and rests, pumped in, the line out holding the fish, a tired fish at the
 * top), then the lift out of it to the angler, the catch hung up to be looked at and taken off the hook.
 */
final class FightStates {
    /** A reel's line: a running fish turns back before it takes more than this. */
    static final double MAX_LINE = Cast.REEL_LINE;
    /** How close (blocks, level) a tired fish comes to the angler before it shows at the surface. */
    static final double LAND_REACH = 3.5D;
    /** A tired fish this near the bank on the angler's side is in as far as it comes: it is lifted out from any distance. */
    static final double BANK_NEAR = 2.0D;
    /** Ticks a hooked fish stays on before it can be landed, and ticks it thrashes at the surface before one more turn lifts it. */
    private static final int MIN_HOOKED = 10;
    private static final int MIN_SURFACE = 8;
    /** Share of the way a hooked fish's speed turns to what it wants each tick. */
    private static final double FISH_INERTIA = 0.2D;
    /** The same while it shakes its head: it whips about. */
    private static final double SHAKE_INERTIA = 0.5D;
    /** Blocks a tick a head shake throws the fish across the line. */
    private static final double SHAKE_DART = 0.06D;
    /** Share of the reel's pull a full line takes away (the crank turns heavy), and the share left while the fish shakes. */
    private static final double REEL_LOAD = 0.35D;
    private static final double SHAKE_STALL = 0.3D;
    /** How fast a fish that got away bolts off. */
    private static final double ESCAPE_SPEED = 0.6D;
    /**
     * A swimmer within {@link #SWIMMER_NEAR} blocks of a hooked fish who has moved {@link #SWIMMER_CLOSES} blocks toward it scares
     * it off the hook; what the swimmer gained fades by {@link #SWIMMER_FADE} a tick. Only the swimmer's own steps count, never
     * the fish reeled in to them.
     */
    static final double SWIMMER_NEAR = 4.0D;
    static final double SWIMMER_CLOSES = 1.5D;
    private static final double SWIMMER_FADE = 0.97D;
    /**
     * How far out from straight across a fish running across swims (share of its way), and how much of its speed it loses as the
     * angler's sweep turns it; it comes round from running straight out over {@link #SIDE_CURVE} ticks.
     */
    private static final double SIDE_OUT = 0.3D;
    private static final double SIDE_SLOWS = 0.6D;
    private static final float SIDE_CURVE = 15.0F;
    /**
     * Junk on the hook: blocks over the bottom the float is drawn down to (the leader and the junk lying under it), and how fast
     * it sinks a tick (it comes up twice as fast).
     */
    static final double SINK_OVER = TackleEntity.JUNK_SINK_OVER;
    private static final double SINK_SPEED = 0.03D;
    /** How high the catch swings on its way out of the water. */
    private static final double LIFT_ARC = 0.8D;
    /** Where it hangs: blocks ahead of the eyes, level, and how far under them. */
    private static final double SHOW_AHEAD = 1.0D;
    private static final double SHOW_RAISE = -0.3D;

    /** With the rod in a tracked hand: slack in the line that is none yet, and the most a sweep of it draws the catch a tick, blocks. */
    private static final double SLACK = 0.3D;
    private static final double MOST_DRAWN = 0.4D;

    /** Ticks a fish hooked by a tracked hand (VR) stays on whatever happens: time to see it and to get ready. */
    static final int HAND_READY = 100;
    /** Ticks of slack after which tracked hands are warned. */
    private static final int SLACK_TOLD = 25;

    private FightStates() {
    }

    /**
     * The fish is on: it runs and rests ({@link FishFight}) while the angler reels; the line out holds it, the drag slipping only at
     * the top of a pull; tired and near, it comes up and thrashes, and one more turn lifts it out. A hooked fish is never lost.
     */
    static final class Fight implements TackleState.Behaviour {
        private float heading;
        private int hookedTicks;
        private int surfaceTicks;
        /** The angler lifted the rod over the catch at the surface (VR): out it comes. */
        private boolean hoisted;
        private boolean surfaced;
        private boolean toldSlack;
        private boolean toldTight;
        private Vec3 fishSpeed = Vec3.ZERO;
        /**
         * Blocks of line out to the fish: it gets no further unless the drag slips. Level, from the angler; from a rod's tip in a tracked
         * hand straight ({@link #level}).
         */
        private double lineLength;
        /** The reel's retrieve against a plain one's. */
        private double retrieve;
        /** How far under its rest junk has drawn the float. */
        private double sunk;
        /** The swimmer nearest the fish last tick, where they were, and how far they have come toward it. */
        @Nullable
        private Player swimmer;
        private Vec3 swimmerWas = Vec3.ZERO;
        private double swimmerCame;
        /** The angler's look last tick, for their own sweep of the rod (in tracked hands the rod's own way: {@link HandLine#sweep}). */
        private float lastYaw;
        private boolean haveYaw;

        @Override
        public void enter(TackleEntity tackle) {
            haveYaw = false;
            swimmer = null;
            swimmerCame = 0.0D;
            Player angler = tackle.angler();
            heading = angler == null ? tackle.randomSource().nextFloat() * Mth.TWO_PI : tackle.onLine.awayFrom(angler);
            hookedTicks = 0;
            surfaceTicks = 0;
            surfaced = false;
            hoisted = false;
            toldSlack = false;
            toldTight = false;
            fishSpeed = Vec3.ZERO;
            sunk = 0.0D;
            lineLength = angler == null ? MAX_LINE : Math.min(MAX_LINE, straight(tackle,
                    tackle.onLine.catchAt().subtract(tackle.reelTip(angler)).horizontalDistance() + 0.5D));
            // With Starcatcher: a hat that turns its wheel's handle faster or slower turns our reel's so.
            retrieve = TackleStats.of(tackle.onLine.landedWith).retrieve() * Starcatcher.effects(angler, ItemStack.EMPTY).reel();
        }

        @Override
        public void tick(TackleEntity tackle) {
            Player angler = tackle.angler();
            FishFight fight = tackle.onLine.fight;
            if (angler == null || fight == null) {
                tackle.discard();
                return;
            }
            hookedTicks++;
            float turn = tackle.reelShare();
            boolean reeling = turn > 0.0F;
            if (tackle.onLine.fish != null && !tackle.onLine.fish.alive()) {
                // Gone from the line (killed, or gone from the world): the only way a hooked fish is lost.
                tackle.lost("it died or left the world");
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.GONE_EVENT);
                tackle.onLine.restart();
                return;
            }
            if ((tackle.onLine.fish != null || tackle.onLine.weighed) && Config.loseFish() && swimmerScares(tackle)) {
                scared(tackle, angler);
                return;
            }
            // The angler's own sweep this tick: against a run across it turns the fish (only the player's turn counts, never the fish
            // drifting across the view).
            float swept = haveYaw ? Mth.wrapDegrees(angler.getYRot() - lastYaw) : 0.0F;
            lastYaw = angler.getYRot();
            haveYaw = true;
            if (tackle.hands.active()) {
                fight.taut(isTaut(tackle));
                warn(tackle, fight);
            }
            Float rodSwept = tackle.hands.sweep(fight.side() != 0);
            fight.pull(-(rodSwept != null ? rodSwept : swept) * fight.side());
            fight.tick(turn, tackle.randomSource());
            if (fight.shookNow()) {
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.SHAKE_EVENT);
            }
            if (fight.sideBegan() && hookedTicks > Hints.READ) {
                Hints.tell(angler, Hints.SIDE);
            }
            if (fight.turnedNow()) {
                tackle.level().broadcastEntityEvent(tackle, TackleEntity.TURNED_EVENT);
            }
            if (fight.escape() != null && Config.loseFish()) {
                escape(tackle, angler, fight.escape());
                return;
            }
            swim(tackle, angler, fight, turn);
            tackle.setTension(fight.tension());
            byte flags = (byte) ((fight.running() ? TackleEntity.RUNNING : 0) | (tackle.onLine.fish != null ? TackleEntity.HOLDS : 0)
                    | (fight.slipping() ? TackleEntity.SLIPPING : 0) | (fight.locked() ? TackleEntity.LOCKED : 0)
                    | (surfaced ? TackleEntity.SURFACED : 0) | (tackle.flag(TackleEntity.REELING) ? TackleEntity.REELING : 0)
                    | (fight.tear() >= FishFight.FORCE_WARN ? TackleEntity.TEARING : 0));
            tackle.setFlags(flags);
            tackle.setSide(fight.side(), fight.sideProgress());
            if (!surfaced && fight.tired() && hookedTicks >= MIN_HOOKED && nearAngler(tackle, angler)) {
                surfaced = true;
                surfaceTicks = 0;
            } else if (surfaced && ++surfaceTicks >= MIN_SURFACE
                    && (hoisted || (tackle.pole() && tackle.hands.active() ? tackle.rodRaised() : reeling))) {
                tackle.setSide(0, 0.0F);
                tackle.to(TackleState.LIFT);
            }
        }

        /** Whether the rod in a tracked hand holds the line to the fish straight. */
        private boolean isTaut(TackleEntity tackle) {
            Vec3 tip = tackle.rodTip();
            if (tip == null) {
                return false;
            }
            Vec3 out = tackle.onLine.catchAt().subtract(tip);
            return tackle.pole() ? out.length() >= tackle.poleLine() + tackle.depth() - SLACK : out.horizontalDistance() >= level(tackle) - SLACK;
        }

        /** Tracked hands are told once each time the line lies slack or is about to tear the hook out, before the fish is lost by it. */
        private void warn(TackleEntity tackle, FishFight fight) {
            boolean slack = fight.slackTicks() >= SLACK_TOLD;
            boolean tight = fight.tear() >= FishFight.FORCE_WARN;
            if (slack && !toldSlack || tight && !toldTight) {
                Hints.say(tackle.angler(), slack ? Hints.SLACK : Hints.TIGHT);
            }
            toldSlack = slack;
            toldTight = tight;
        }

        /** Lifts the catch out by the rod, if it lies tired at the surface. */
        boolean hoist() {
            hoisted |= surfaced;
            return surfaced;
        }

        /**
         * The fish swims: away while it runs, a little while it rests, in toward the angler (head first, the hook in its mouth) while
         * the line comes in. It runs deep, rests mid-water, comes up as it is reeled and thrashes at the top when tired. The float
         * follows it on the line over it. Without a live fish (junk, a test's catch) the float itself is moved. The crank turned
         * slower than a held use ({@code turn} under 1) moves it by that share as reeled and for the rest as let go.
         */
        private void swim(TackleEntity tackle, Player angler, FishFight fight, float turn) {
            boolean reeling = turn > 0.0F;
            boolean pole = tackle.pole();
            Vec3 at = tackle.onLine.catchAt();
            Vec3 anchor = pole ? tackle.poleTip(angler) : tackle.reelTip(angler);
            Vec3 toward = new Vec3(anchor.x - at.x, 0.0D, anchor.z - at.z);
            double distance = toward.length();
            toward = distance > 1.0E-4D ? toward.scale(1.0D / distance) : Vec3.ZERO;
            double vx = 0.0D;
            double vz = 0.0D;
            double runX = 0.0D;
            double runZ = 0.0D;
            boolean gains = reeling && !fight.locked() && !takesUpSlack(tackle, distance, turn);
            if (fight.running()) {
                heading += (float) tackle.randomSource().triangle(0.0D, 0.08D);
                double speed = fight.runSpeed();
                int side = fight.side();
                if (side != 0) {
                    // Across the line, round the angler, a little outward, curving in from straight out; as the angler's sweep turns
                    // it, it slows and its head comes round outward.
                    float progress = fight.sideProgress();
                    double curve = Math.min(1.0D, fight.sideTicks() / SIDE_CURVE);
                    double out = Mth.lerp(curve, 1.0D, SIDE_OUT);
                    out = Mth.lerp(progress, out, 0.9D);
                    double ax = toward.z * side * (1.0D - out) - toward.x * out;
                    double az = -toward.x * side * (1.0D - out) - toward.z * out;
                    heading = (float) Mth.atan2(az, ax);
                    speed *= 1.0D - SIDE_SLOWS * progress;
                }
                runX = Mth.cos(heading) * speed;
                runZ = Mth.sin(heading) * speed;
                vx = runX;
                vz = runZ;
                if (!pole && distance > MAX_LINE) {
                    fight.endRun();
                    heading = tackle.onLine.awayFrom(angler) + Mth.PI;
                }
            } else if (surfaced) {
                // Thrashing at the top: it turns about and pulls a little.
                heading += (float) tackle.randomSource().triangle(0.0D, 0.8D);
                vx = Mth.cos(heading) * 0.015D;
                vz = Mth.sin(heading) * 0.015D;
            } else if (distance < (pole ? tackle.poleLine() + 1.0D : MAX_LINE)) {
                // On the hook a fish never gives in: it panics and swims away from the angler in a zigzag, always pulling, harder
                // while fresh. The reel gains on it only by what its pull leaves.
                double away = Mth.atan2(-toward.z, -toward.x) + Mth.sin(hookedTicks * 0.12F) * 0.6D;
                heading = (float) away;
                double resist = (pole ? WaterStates.POLE_PULL : WaterStates.REEL_PULL) * fight.resist();
                vx = Math.cos(away) * resist;
                vz = Math.sin(away) * resist;
            }
            if (fight.shaking() && !surfaced) {
                // A head shake: it whips side to side across the line.
                heading += (float) tackle.randomSource().triangle(0.0D, 0.9D);
                double side = Mth.sin(hookedTicks * 1.7F) * SHAKE_DART;
                vx += -toward.z * side;
                vz += toward.x * side;
            }
            // The line out holds the fish: while the reel is not turned no line is given, and only the drag slipping lets it take more.
            // Reeled in, the line out shortens with it.
            double room = pole || fight.slipping() ? Double.MAX_VALUE : Math.max(0.0D, level(tackle) - distance);
            Vec3 free = new Vec3(vx, 0.0D, vz);
            Vec3 step = held(free, toward, room);
            boolean checked = step != free;
            if (gains) {
                // The reel's pull holds a running fish back.
                Vec3 reeled = free.subtract(new Vec3(runX, 0.0D, runZ).scale(0.5D));
                if (!surfaced && distance > 1.0D) {
                    // The reel turns heavier as the line tightens, and stalls while the fish shakes its head.
                    double load = (1.0D - REEL_LOAD * fight.tension()) * (fight.shaking() ? SHAKE_STALL : 1.0D);
                    double pull = (pole ? WaterStates.POLE_PULL : WaterStates.REEL_PULL * retrieve) * fight.gain() * load;
                    reeled = reeled.add(toward.scale(pull));
                }
                Vec3 in = held(reeled, toward, room);
                checked = in != reeled || checked && turn < 1.0F;
                step = turn < 1.0F ? step.lerp(in, turn) : in;
            }
            vx = step.x;
            vz = step.z;
            if (checked && fight.running()) {
                // Held on the line, a running fish turns about and pulls across.
                heading += (float) tackle.randomSource().triangle(0.0D, 0.6D);
            }
            LiveFish fish = tackle.onLine.fish;
            double middle = fish != null ? at.y + fish.entity().getBbHeight() * 0.5D : tackle.getY();
            if (!WaterSurface.open(tackle.level(), at.x + vx * 2.0D, middle, at.z + vz * 2.0D)) {
                // The bank or a block: the fish turns along it, the line brings it no further.
                if (fight.side() != 0) {
                    // A run across ends at the bank.
                    fight.endRun();
                } else if (fight.running()) {
                    heading += Mth.HALF_PI * (tackle.randomSource().nextBoolean() ? 1.0F : -1.0F);
                }
                vx = 0.0D;
                vz = 0.0D;
            }
            if (fish != null) {
                swimFish(tackle, angler, fish, fight, reeling, at, new Vec3(vx, 0.0D, vz));
                holdOnLine(tackle, angler, fight, gains);
                return;
            }
            // Dead weight (junk) or a fish with nothing to show: the float is what the line draws, a little under while it runs.
            double offset = fight.running() ? -0.12D : -0.02D;
            if (fight.power() <= 0) {
                // Junk is heavy: it lies on the bottom and draws the float down to just over it, dragged along the bottom as it is
                // reeled; by the bank it comes up under the float for the lift.
                double want = surfaced ? -0.05D : Math.min(-0.15D, sinkDepth(tackle));
                sunk += Clamp.clamp(want - sunk, -SINK_SPEED, SINK_SPEED * 2.0D);
                offset = sunk;
            }
            tackle.water.tick(tackle, new Vec3(vx, 0.0D, vz), 1.0D, offset);
            holdOnLine(tackle, angler, fight, gains);
            if (fight.running() || reeling) {
                tackle.setYRot((float) (Mth.atan2(vx, vz) * Mth.RAD_TO_DEG));
            }
        }

        /** {@code step} as far as the line lets it: no more than {@code room} blocks away from where it is drawn {@code toward}. */
        private static Vec3 held(Vec3 step, Vec3 toward, double room) {
            double outward = -step.dot(toward);
            return outward > room ? step.add(toward.scale(outward - room)) : step;
        }

        private void swimFish(TackleEntity tackle, Player angler, LiveFish fish, FishFight fight, boolean reeling, Vec3 at, Vec3 flat) {
            float height = fish.entity().getBbHeight();
            double surface = WaterSurface.at(tackle.level(), at.add(0.0D, height + 0.2D, 0.0D));
            if (Double.isNaN(surface)) {
                surface = at.y + height;
            }
            double floor = WaterSurface.floor(tackle.level(), at.add(0.0D, height * 0.5D, 0.0D));
            double depth;
            if (surfaced) {
                depth = height * 0.6D;
            } else if (fight.running()) {
                depth = height + 1.6D;
            } else if (reeling) {
                depth = height + 0.4D;
            } else {
                depth = height + 0.8D;
            }
            double targetY = Math.max(floor + 0.05D, surface - depth);
            double vy = Clamp.clamp((targetY - at.y) * 0.2D, -0.06D, 0.06D);
            // It keeps its head away from the angler, pulling, and sways; reeled in, it is drawn back by the mouth, never spun about.
            boolean whips = surfaced || fight.shaking();
            float face = whips ? (float) (heading + Mth.sin(hookedTicks * 0.5F) * 0.8D) : heading;
            // A fish has weight: it gathers way and loses it over a few ticks, never jumps from one way to another.
            fishSpeed = fishSpeed.lerp(flat.add(0.0D, vy, 0.0D), fight.shaking() ? SHAKE_INERTIA : FISH_INERTIA);
            fish.swimFacing(fishSpeed, (float) Math.cos(face), (float) Math.sin(face), surfaced ? 9.0F : whips ? 12.0F : 4.0F);
            if (tackle.pole()) {
                // The pole's line holds the fish: no further from the tip than the line and the float's drop.
                Vec3 tip = tackle.poleTip(angler);
                Vec3 out = fish.position().subtract(tip).multiply(1.0D, 0.0D, 1.0D);
                double reach = tackle.poleLine() + tackle.depth();
                if (tackle.rodTip() != null) {
                    // As far as the tip's height leaves of it, and as the rod gives.
                    double high = tip.y - fish.position().y;
                    reach = Math.sqrt(Math.max(0.25D, Mth.square(reach + TackleEntity.GIVES) - high * high));
                }
                if (out.length() > reach) {
                    double over = out.length() - reach;
                    fish.shift(out.normalize().scale(-(tackle.rodTip() == null ? over : Math.min(over, MOST_DRAWN))));
                }
            }
            tackle.water.drag(tackle, LiveFish.mouth(fish.entity(), 1.0F), tackle.tension());
        }

        /**
         * The line out holds the catch where its own swimming would take it further (it keeps some way on): no further than the line,
         * unless the drag slips and gives it more. Reeled in, the line out shortens with it.
         */
        private void holdOnLine(TackleEntity tackle, Player angler, FishFight fight, boolean gains) {
            if (tackle.pole()) {
                return;
            }
            Vec3 out = tackle.onLine.catchAt().subtract(tackle.reelTip(angler)).multiply(1.0D, 0.0D, 1.0D);
            double distance = out.length();
            double length = level(tackle);
            if (fight.slipping()) {
                lineLength = Math.min(MAX_LINE, Math.max(lineLength, straight(tackle, distance)));
            } else if (distance > length && distance > 1.0E-4D) {
                // A rod swept back by the arm draws the catch along, not at one jerk.
                double over = tackle.rodTip() == null ? distance - length : Math.min(distance - length, MOST_DRAWN);
                Vec3 back = out.scale(-over / distance);
                LiveFish fish = tackle.onLine.fish;
                if (fish != null) {
                    fish.shift(back);
                    tackle.water.drag(tackle, LiveFish.mouth(fish.entity(), 1.0F), tackle.tension());
                } else {
                    // No fish to show (junk, dead weight): the float itself is what the line holds.
                    tackle.setPos(tackle.getX() + back.x, tackle.getY(), tackle.getZ() + back.z);
                }
            } else if (gains) {
                lineLength = Math.min(lineLength, straight(tackle, Math.max(distance, 1.0D)));
            }
        }

        /** How far over the catch the tip of a rod in a tracked hand is; 0 with none, where the line is counted level. */
        private static double tipHeight(TackleEntity tackle) {
            Vec3 tip = tackle.rodTip();
            return tip == null ? 0.0D : tip.y - tackle.onLine.catchAt().y;
        }

        /** The line's length to a catch {@code level} blocks off. */
        private static double straight(TackleEntity tackle, double level) {
            return Math.hypot(level, tipHeight(tackle));
        }

        /** How far off, level, the line out lets the catch be. */
        private double level(TackleEntity tackle) {
            double high = tipHeight(tackle);
            return high == 0.0D ? lineLength : Math.sqrt(Math.max(1.0D, lineLength * lineLength - high * high));
        }

        /**
         * A rod in a tracked hand lowered, or a fish come nearer, leaves the line slack: the crank takes that up first, at a retrieve's
         * pace, and draws nothing meanwhile. So no line is won by the rod alone.
         */
        private boolean takesUpSlack(TackleEntity tackle, double distance, float turn) {
            if (tackle.pole() || tackle.rodTip() == null || level(tackle) - distance <= SLACK) {
                return false;
            }
            double taken = WaterStates.REEL_PULL * retrieve * turn * 2.0D;
            lineLength = Math.max(straight(tackle, distance), lineLength - taken);
            return true;
        }

        /**
         * The fish got away by the angler's mistake: it bolts off free, the bait goes with it, and the empty float is back on the
         * water. The first time, a hint says what went wrong.
         */
        private static void escape(TackleEntity tackle, Player angler, FishFight.Escape how) {
            tackle.level().broadcastEntityEvent(tackle, how == FishFight.Escape.TORN ? TackleEntity.TORN_EVENT : TackleEntity.THROWN_EVENT);
            Landing.useBait(angler, AnglerLink.rodInHand(angler), tackle.randomSource());
            tackle.lost(how == FishFight.Escape.TORN ? "cranked on at the line's top until the hook tore out" : "it shook the hook off a slack line");
            tackle.tell(how == FishFight.Escape.TORN ? Hints.TORN : Hints.THROWN);
            tackle.onLine.restart(ESCAPE_SPEED);
        }

        /**
         * Whether a player swimming at the hooked fish has come close enough to scare it: in the water, not in a boat, within
         * {@link #SWIMMER_NEAR}, and {@link #SWIMMER_CLOSES} blocks of their own way toward it. A player standing still, on the bank
         * or in a boat never scares it, however near the fight brings it.
         */
        private boolean swimmerScares(TackleEntity tackle) {
            Vec3 fish = tackle.onLine.catchAt();
            Player nearest = tackle.level().getNearestPlayer(fish.x, fish.y, fish.z, SWIMMER_NEAR,
                    entity -> entity instanceof Player player && SwimmerPanicGoal.swimming(tackle.level(), player));
            if (nearest != swimmer) {
                swimmer = nearest;
                swimmerCame = 0.0D;
                swimmerWas = nearest == null ? Vec3.ZERO : nearest.position();
                return false;
            }
            if (nearest == null) {
                return false;
            }
            // Level only: a swimmer bobbing at the surface comes no nearer.
            Vec3 step = nearest.position().subtract(swimmerWas).multiply(1.0D, 0.0D, 1.0D);
            swimmerWas = nearest.position();
            Vec3 toFish = fish.subtract(nearest.position()).multiply(1.0D, 0.0D, 1.0D);
            double toward = toFish.lengthSqr() < 1.0e-6D ? 0.0D : Clamp.clamp(step.dot(toFish.normalize()), 0.0D, 1.0D);
            swimmerCame = swimmerCame * SWIMMER_FADE + toward;
            return swimmerCame >= SWIMMER_CLOSES;
        }

        /** A swimmer came at the fish: it tears off with the bait and bolts, the empty float back on the water. */
        private void scared(TackleEntity tackle, Player angler) {
            swimmer = null;
            swimmerCame = 0.0D;
            tackle.lost("scared by a swimmer");
            tackle.level().broadcastEntityEvent(tackle, TackleEntity.THROWN_EVENT);
            Landing.useBait(angler, AnglerLink.rodInHand(angler), tackle.randomSource());
            tackle.onLine.restart(ESCAPE_SPEED);
        }

        /**
         * How far under its rest the float sinks with junk on the hook: down to {@link #SINK_OVER} over the bottom, the junk lying on
         * it; at the most the water allows.
         */
        private static double sinkDepth(TackleEntity tackle) {
            double surface = WaterSurface.at(tackle.level(), tackle.position().add(0.0D, 0.3D, 0.0D));
            if (Double.isNaN(surface)) {
                return -0.02D;
            }
            double floor = WaterSurface.floor(tackle.level(), new Vec3(tackle.getX(), surface - 0.05D, tackle.getZ()));
            return floor + SINK_OVER - (surface - TackleEntity.SIT);
        }

        /**
         * Whether a tired fish is close enough to lift out: near the angler, on a pole's line, or brought in as far as the water lets
         * it, the bank between it and the angler within {@link #BANK_NEAR}, however far back from the water the angler stands.
         */
        private static boolean nearAngler(TackleEntity tackle, Player angler) {
            Vec3 at = tackle.onLine.catchAt();
            double distance = at.subtract(angler.position()).horizontalDistance();
            if (tackle.pole() || distance <= LAND_REACH) {
                return true;
            }
            Vec3 step = new Vec3(angler.getX() - at.x, 0.0D, angler.getZ() - at.z).normalize();
            for (double ahead = 0.5D; ahead <= BANK_NEAR; ahead += 0.5D) {
                if (!WaterSurface.open(tackle.level(), at.x + step.x * ahead, tackle.getY(), at.z + step.z * ahead)) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * One more turn and the catch leaves the water: the live fish becomes the catch on the hook. It swings out on the line to
     * just in front of the angler and hangs there, following where they look, while the free hand takes it off; then it is landed.
     * An angler with tracked hands (VR) takes it off with their own: it waits for that a while.
     */
    static final class Lift implements TackleState.Behaviour {
        /** Ticks the catch hangs at most for a tracked hand to take it. */
        private static final int HAND_WAIT = 200;
        private int ticks;
        /** The catch was taken, by a tracked hand or by a use: it is landed once it has hung {@link Catch#HANG} ticks. */
        private boolean taken;
        private boolean byHand;
        private Vec3 from = Vec3.ZERO;

        @Override
        public void enter(TackleEntity tackle) {
            ticks = 0;
            taken = false;
            byHand = false;
            // The line is in: the reel stops, whatever the hand still holds.
            tackle.reelTicks = 0;
            tackle.setFlags((byte) 0);
            from = tackle.onLine.fish != null ? LiveFish.mouth(tackle.onLine.fish.entity(), 1.0F) : tackle.position();
            tackle.onLine.liftFish();
            tackle.setPos(from.x, from.y, from.z);
        }

        @Override
        public void tick(TackleEntity tackle) {
            Player angler = tackle.angler();
            if (angler == null) {
                tackle.discard();
                return;
            }
            ticks++;
            int swing = Catch.liftTicks(tackle.pole());
            Vec3 to = showPoint(angler);
            Vec3 now;
            if (ticks <= swing) {
                float t = (float) ticks / swing;
                float eased = t * t * (3.0F - 2.0F * t);
                now = from.lerp(to, eased).add(0.0D, Mth.sin(Mth.PI * t) * LIFT_ARC, 0.0D);
                tackle.setTension(0.6F * (1.0F - t));
            } else {
                // Hanging: it trails the look a little, as a weight on a line does, and bobs gently.
                float shown = ticks - swing;
                now = tackle.position().lerp(to, 0.3D).add(0.0D, Mth.sin(shown * 0.25F) * 0.004D, 0.0D);
            }
            tackle.setPos(now.x, now.y, now.z);
            boolean over = tackle.hands.takes() ? ticks >= swing + HAND_WAIT : ticks >= swing + tackle.hang() + Catch.UNHOOK;
            if (over || taken && ticks >= swing + Catch.HANG) {
                Landing.land(tackle, angler, byHand);
            } else if (tackle.waits() != tackle.hands.takes()) {
                tackle.setFlags(tackle.hands.takes() ? TackleEntity.WAITS : 0);
            }
        }

        /** Takes the catch off for a hand, if it waits for one. */
        boolean take(TackleEntity tackle, boolean hand) {
            if (taken || !tackle.hands.takes()) {
                return false;
            }
            taken = true;
            byHand = hand;
            return true;
        }

        /** Whether a tracked hand has closed on the catch. */
        boolean takenByHand() {
            return byHand;
        }

        /** Ticks into the lift, for the tests. */
        int ticks() {
            return ticks;
        }

        /**
         * Where the catch comes to hang while it is shown: about under the rod's tip, in front of the angler. A client hangs it from
         * the tip it draws (its own swing); this is where the server keeps it, and where it lands from.
         */
        private static Vec3 showPoint(Player angler) {
            Vec3 look = angler.getLookAngle().multiply(1.0D, 0.0D, 1.0D);
            look = look.lengthSqr() < 1.0E-4D ? Vec3.ZERO : look.normalize();
            return angler.getEyePosition().add(look.scale(SHOW_AHEAD)).add(0.0D, SHOW_RAISE, 0.0D);
        }
    }
}
