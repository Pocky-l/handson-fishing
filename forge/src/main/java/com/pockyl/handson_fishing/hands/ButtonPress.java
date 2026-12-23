package com.pockyl.handson_fishing.hands;

/**
 * One button that says two things: pressed shortly, or held. Asked as often as the button is looked at, at least once a frame; what a
 * press was is told once, a short one as it is let go and a held one as it has been held long enough. No client class: the game tests
 * read it on a server.
 */
public final class ButtonPress {
    /** Seconds after which a press is a held one. */
    public static final double HELD = 0.4D;
    /** Longer than this between two looks counts as this much: the game stood still, and the button was not looked at. */
    private static final double LONGEST = 0.1D;

    /** What a look at the button brought. */
    public enum Said {
        NOTHING, SHORT, HELD
    }

    private enum Phase {
        UP, DOWN, SPENT
    }

    private Phase phase = Phase.UP;
    private double seconds;

    /**
     * @param clicked whether it was pressed since the last look, even if it is up again already; a key's repeats count for nothing
     * @param down    whether it is down now
     * @param passed  seconds since the last look
     */
    public Said look(boolean clicked, boolean down, double passed) {
        switch (phase) {
            case UP -> {
                if (!clicked) {
                    return Said.NOTHING;
                }
                seconds = 0.0D;
                phase = Phase.DOWN;
            }
            case DOWN -> seconds += Math.min(Math.max(passed, 0.0D), LONGEST);
            case SPENT -> {
                if (!down) {
                    phase = Phase.UP;
                }
                return Said.NOTHING;
            }
        }
        if (!down) {
            phase = Phase.UP;
            return Said.SHORT;
        }
        if (seconds >= HELD) {
            phase = Phase.SPENT;
            return Said.HELD;
        }
        return Said.NOTHING;
    }

    /** Whether a press is under way that has said nothing yet. */
    public boolean waits() {
        return phase == Phase.DOWN;
    }

    /** Forgets the press under way: it says nothing any more. */
    public void forget() {
        phase = Phase.UP;
    }
}
