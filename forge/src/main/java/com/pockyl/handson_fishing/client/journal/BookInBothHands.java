package com.pockyl.handson_fishing.client.journal;

import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * The open journal carried by both hands (VR): each goes on having the point of the book it took. The line
 * between the two carries the book, its turn about that line is the mean of both hands', and pulling the hands apart or together makes
 * the book bigger or smaller. Metres of the player's from the first hand's place, turned as the world is. Plain numbers, no client.
 */
final class BookInBothHands {
    /** Nearer to each other than this (the book's pixels) the hands would turn it wildly. */
    private static final float LEAST_APART = 3.0F;

    /** The points of the book in the first hand and from there to the second's, in the book's pixels. */
    private final Vector3f held;
    private final Vector3f apart;
    private final Quaternionf byFirst;
    private final Quaternionf bySecond;

    private BookInBothHands(Vector3f held, Vector3f apart, Quaternionf byFirst, Quaternionf bySecond) {
        this.held = held;
        this.apart = apart;
        this.byFirst = byFirst;
        this.bySecond = bySecond;
    }

    /**
     * The second hand takes hold.
     *
     * @param middle the book's middle in the first hand's space
     * @param turn   the book's turn in that hand
     * @param size   how much bigger than its own size it is
     * @param second the second hand's place from the first's
     * @return null when the hands are too near each other for it
     */
    static BookInBothHands take(Vector3fc middle, Quaternionfc turn, float size, Quaternionfc firstTurn, Vector3fc second, Quaternionfc secondTurn) {
        Vector3f held = toBook(middle, turn, size, new Vector3f());
        Vector3f taken = toBook(middle, turn, size, new Quaternionf(firstTurn).conjugate().transform(second, new Vector3f()));
        Vector3f apart = taken.sub(held);
        if (apart.length() < LEAST_APART) {
            return null;
        }
        Quaternionf inWorld = new Quaternionf(firstTurn).mul(turn);
        return new BookInBothHands(held, apart, new Quaternionf(turn), new Quaternionf(secondTurn).conjugate().mul(inWorld));
    }

    private static Vector3f toBook(Vector3fc middle, Quaternionfc turn, float size, Vector3f inHand) {
        return new Quaternionf(turn).conjugate().transform(inHand.sub(middle)).div(BookPlace.PIXEL * size);
    }

    /** The book as the hands have it now: its middle and its turn in the first hand's space, and its size. */
    record Carried(Vector3f middle, Quaternionf turn, float size) {
    }

    /** @param second the second hand's place from the first's */
    Carried carry(Quaternionfc firstTurn, Vector3fc second, Quaternionfc secondTurn) {
        Vector3f way = new Vector3f(second);
        float size = BookPlace.clampSize(way.length() / apart.length() / BookPlace.PIXEL);
        Quaternionf turn = along(new Quaternionf(firstTurn).mul(byFirst), way)
                .slerp(along(new Quaternionf(secondTurn).mul(bySecond), way), 0.5F);
        Quaternionf inFirst = new Quaternionf(firstTurn).conjugate().mul(turn).normalize();
        Vector3f middle = inFirst.transform(held, new Vector3f()).mul(-BookPlace.PIXEL * size);
        return new Carried(middle, inFirst, size);
    }

    /** The turn changed by the least that brings the line between the hands' points onto {@code way}. */
    private Quaternionf along(Quaternionf turn, Vector3f way) {
        return new Quaternionf().rotationTo(turn.transform(apart, new Vector3f()), way).mul(turn);
    }
}
