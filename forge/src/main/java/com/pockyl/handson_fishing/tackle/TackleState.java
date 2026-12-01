package com.pockyl.handson_fishing.tackle;

import java.util.EnumMap;
import java.util.Map;

/**
 * Where a cast is, from the swing back to the catch in hand: one state at a time, decided by the server ({@link TackleEntity#to})
 * and synced to clients. What each does on the server is its {@link Behaviour}.
 */
public enum TackleState {
    /** The float is still on the rod while it swings back (held use keeps it there, charging the cast). */
    WIND_UP,
    /** In the air on the cast's curve. */
    FLIGHT,
    /** On land, or falling to it: a use takes it back. */
    GROUND,
    /** Just down on the water: the float plops in, bobs and comes to rest. */
    SETTLE,
    /** Lying still on the water; something may come. */
    WAIT,
    /** An empty line drawn in over the water while use is held. */
    REEL,
    /** A bare hook (no float) going down to the bottom; nothing bites it. */
    SINK,
    /** A fish swims to the hook and circles the bait. */
    APPROACH,
    /** The fish tries the bait: the float twitches. A click strikes. */
    NIBBLE,
    /** The fish takes and swims off with it, the float under. A click strikes. */
    TAKE,
    /** The hook caught on something: the float dips and leans. A click pulls it free with it. */
    SNAG,
    /** The fish is on: it runs and rests while the angler reels. */
    FIGHT,
    /** The catch swings out of the water to the angler, hangs a moment and is taken off the hook. */
    LIFT,
    /** A spoon under the water: it flutters down while left, comes in while reeled; a predator may come for it while it moves. */
    SPOON,
    /** A predator darts at the spoon from below; the retrieve goes on. */
    CHASE,
    /** The predator has the spoon: the line goes straight. A fresh click strikes. */
    HIT;

    private static final TackleState[] VALUES = values();

    /** What every state does, made anew for each tackle: each keeps its own counters. */
    static Map<TackleState, Behaviour> behaviours() {
        Map<TackleState, Behaviour> all = new EnumMap<>(TackleState.class);
        all.put(WIND_UP, new CastStates.WindUp());
        all.put(FLIGHT, new CastStates.Flight());
        all.put(GROUND, new CastStates.Ground());
        all.put(SINK, new CastStates.Sink());
        all.put(SETTLE, new WaterStates.Settle());
        all.put(WAIT, new WaterStates.Wait());
        all.put(REEL, new WaterStates.Reel());
        all.put(APPROACH, new BiteStates.Approach());
        all.put(NIBBLE, new BiteStates.Nibble());
        all.put(TAKE, new BiteStates.Take());
        all.put(SNAG, new BiteStates.Snag());
        all.put(FIGHT, new FightStates.Fight());
        all.put(LIFT, new FightStates.Lift());
        all.put(SPOON, new SpoonStates.Swim());
        all.put(CHASE, new SpoonStates.Chase());
        all.put(HIT, new SpoonStates.Hit());
        return all;
    }

    public static TackleState byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : WAIT;
    }

    /** Whether the float (or the spoon) is in the water, waiting or being reeled, with nothing on. */
    public boolean empty() {
        return this == SETTLE || this == WAIT || this == REEL || this == APPROACH || this == SPOON || this == CHASE;
    }

    /** Whether something is at the bait: a click now strikes (a spoon's hit: a fresh click only). */
    public boolean biting() {
        return this == NIBBLE || this == TAKE || this == SNAG || this == HIT;
    }

    /** Whether a spoon is in the water: swimming, chased or held by a fish. */
    public boolean spoon() {
        return this == SPOON || this == CHASE || this == HIT;
    }

    /** Whether a catch is on the line. */
    public boolean fighting() {
        return this == FIGHT || this == LIFT;
    }

    /** Whether the float is on (or pulled under) the water. */
    public boolean onWater() {
        return empty() || biting() || this == FIGHT;
    }

    /** What a state does on the server: entered, ticked, left, always through {@link TackleEntity#to}. */
    public interface Behaviour {
        default void enter(TackleEntity tackle) {
        }

        void tick(TackleEntity tackle);

        default void exit(TackleEntity tackle) {
        }
    }
}
