package com.pockyl.handson_fishing.tackle;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * How a client moves a tackle: never by itself, but along the cast's own curve while it flies (the same numbers the server
 * steps), and otherwise to each place the server sends, glided over a couple of ticks; on the rod it is kept at the angler.
 * Drawn between ticks by the game's own easing of the old and the new place.
 */
final class TackleTrack {
    /** Ticks a client takes to glide to each place the server sends. */
    private static final int LERP_STEPS = 2;
    /** Ticks a client's own flight may go on after the server's has ended before it follows the server instead. */
    private static final int FLIGHT_OVERRUN = 6;

    private double x;
    private double y;
    private double z;
    private int steps;
    private boolean flightDone;
    private int overrun;
    /** The tick (of the tackle) the flight began on this client: the cast's forward stroke plays from it. */
    int launchTick = -1;

    /** The server's place: kept as the target to glide to, never jumped to. */
    void target(double toX, double toY, double toZ) {
        x = toX;
        y = toY;
        z = toZ;
        steps = LERP_STEPS;
    }

    /** Seen mid-cast: the flight began {@code flown} ticks before now, and may be over already. */
    void joined(int tick, int flown, boolean over) {
        launchTick = tick - flown;
        flightDone = over;
    }

    void tick(TackleEntity tackle) {
        if (tackle.flight == null) {
            CastFlight.Launch launch = CastFlight.Launch.read(tackle.launchTag());
            if (launch != null) {
                tackle.flight = new CastFlight(launch);
                launchTick = tackle.tickCount;
                tackle.setPos(launch.start().x, launch.start().y, launch.start().z);
                tackle.xo = tackle.getX();
                tackle.yo = tackle.getY();
                tackle.zo = tackle.getZ();
            }
        }
        TackleState shown = tackle.state();
        CastFlight flight = tackle.flight;
        if (flight == null) {
            Player holder = tackle.angler();
            if (shown == TackleState.WIND_UP && holder != null) {
                // On the rod: kept by the angler, drawn with the rod's rope.
                Vec3 start = Cast.start(holder);
                tackle.setPos(start.x, start.y, start.z);
                return;
            }
            follow(tackle);
            return;
        }
        if (!flightDone) {
            Vec3 from = flight.step();
            CastFlight.Hit hit = flight.hit(tackle.level(), tackle, from);
            if (hit != null) {
                Vec3 down = Cast.landing(hit, flight.velocity());
                tackle.setPos(down.x, down.y, down.z);
                flightDone = true;
            } else {
                tackle.setPos(flight.position().x, flight.position().y, flight.position().z);
                if (shown != TackleState.FLIGHT && ++overrun > FLIGHT_OVERRUN) {
                    flightDone = true;
                }
            }
            return;
        }
        follow(tackle);
    }

    private void follow(TackleEntity tackle) {
        if (steps > 0) {
            double toX = tackle.getX() + (x - tackle.getX()) / steps;
            double toY = tackle.getY() + (y - tackle.getY()) / steps;
            double toZ = tackle.getZ() + (z - tackle.getZ()) / steps;
            steps--;
            tackle.setPos(toX, toY, toZ);
        }
    }
}
