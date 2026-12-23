package com.pockyl.handson_fishing.hands;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How far a hand moved by itself since the last pose: not carried along by the player walking, leaning, turning round or being
 * turned by the game, and not because something else (the rod in the other hand) moved past it. Of its way over the ground, its way
 * from the head and its way as the turning head sees it, the shortest: a hand at rest on the body or in the room makes none.
 */
public final class HandWay {
    private Vec3 palm = Vec3.ZERO;
    private Vec3 fromHead = Vec3.ZERO;
    private double lookYaw;
    private boolean known;

    /**
     * One pose more.
     *
     * @param at   the palm, metres from the player's feet, world axes
     * @param head the eyes, as {@code at}
     * @param look the way the head looks
     * @return metres the hand moved by itself since the last pose; none for the first
     */
    public Vec3 tick(Vec3 at, Vec3 head, Vec3 look) {
        if (!Turns.finite(at) || !Turns.finite(head) || !Turns.finite(look)) {
            reset();
            return Vec3.ZERO;
        }
        Vec3 off = at.subtract(head);
        // Straight up or down the look has no way of its own: the last one stands.
        double yaw = Turns.level(look).length() < 0.1D ? lookYaw : Turns.yaw(look);
        Vec3 room = at.subtract(palm);
        Vec3 body = off.subtract(fromHead);
        Vec3 turned = off.subtract(Turns.turn(fromHead, Mth.wrapDegrees(yaw - lookYaw)));
        boolean first = !known;
        palm = at;
        fromHead = off;
        lookYaw = yaw;
        known = true;
        if (first) {
            return Vec3.ZERO;
        }
        Vec3 least = body.lengthSqr() < room.lengthSqr() ? body : room;
        return turned.lengthSqr() < least.lengthSqr() ? turned : least;
    }

    public void reset() {
        known = false;
    }
}
