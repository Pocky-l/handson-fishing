package com.pockyl.handson_fishing.client.vr;

import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.hands.LiftStrike;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

/** One line in the log for each bite a tracked hand (VR) had: how long it lasted, how the rod was moved meanwhile, what came of it. */
final class BiteLog {
    private final StringBuilder states = new StringBuilder();
    @Nullable
    private TackleState state;
    private int ticks;
    /** Ticks since the bite began, and at which of them the rod struck; -1 for not. */
    private int age;
    private int struckAt = -1;
    /** Ticks since the rod last struck, bite or none. */
    private int sinceStrike = Integer.MAX_VALUE;

    void struck() {
        sinceStrike = 0;
        struckAt = struckAt < 0 && state != null ? age : struckAt;
    }

    /** Once a tick, {@code hands} telling whether tracked hands have the rod. */
    void tick(@Nullable TackleEntity tackle, boolean hands, LiftStrike lift) {
        sinceStrike = sinceStrike == Integer.MAX_VALUE ? sinceStrike : sinceStrike + 1;
        TackleState now = tackle == null || !hands ? null : tackle.state();
        boolean bites = now != null && now.biting();
        if (state == null && !bites) {
            return;
        }
        if (state == null) {
            states.setLength(0);
            age = 0;
            struckAt = -1;
            lift.watch();
        }
        if (now != state) {
            if (state != null) {
                states.append(state).append(' ').append(ticks).append(" ticks, ");
            }
            ticks = 0;
        }
        state = bites ? now : null;
        ticks++;
        age++;
        if (bites || !RodHandling.logs()) {
            return;
        }
        String came = now == TackleState.FIGHT || now == TackleState.LIFT ? "hooked" : now == null ? "the line is in" : "not hooked, " + now;
        String struck = struckAt >= 0 ? "struck " + struckAt + " ticks into it" : now == TackleState.FIGHT ? "struck just before it, or by the line"
                : sinceStrike < 40 ? "struck " + sinceStrike + " ticks ago, before it" : "no strike seen";
        HandsOnFishing.LOGGER.info("Strike by hand: {}{}; {}; at best {}", states, came, struck, lift.best());
    }
}
