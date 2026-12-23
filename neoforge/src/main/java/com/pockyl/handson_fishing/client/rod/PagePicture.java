package com.pockyl.handson_fishing.client.rod;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A rod drawn as a picture: in an inventory slot, on a page of a book, which draws its icons as a slot does, or in no display
 * context, pressed nearly flat onto the paper. What hangs from such a rod hangs down the page (or the slot), whichever way the book is turned, and knows nothing
 * of the world: no rope swings there.
 *
 * @param down  down the page, in the space of the item's model
 * @param front out of the page, to its reader, in the same space
 */
public record PagePicture(Vector3f down, Vector3f front) {
    /** A pose under this part of an even one's volume is pressed flat: a page's is some hundredths of it, a scene's is all of it. */
    private static final float FLAT = 0.2F;

    /** Whether {@code pose} presses what it draws flat, whichever way it turns, sizes or mirrors it. */
    public static boolean pressed(Matrix4f pose) {
        Vector3f x = pose.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F));
        Vector3f y = pose.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
        Vector3f z = pose.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F));
        double even = Math.pow((x.lengthSquared() + y.lengthSquared() + z.lengthSquared()) / 3.0D, 1.5D);
        return even > 0.0D && Math.abs(x.cross(y, new Vector3f()).dot(z)) < FLAT * even;
    }

    /** @param icon the transform the item is turned with on the page: its GUI one, y up and z to the reader once it is applied */
    public static PagePicture of(Matrix4f icon) {
        Matrix4f back = new Matrix4f(icon).invert();
        return new PagePicture(back.transformDirection(new Vector3f(0.0F, -1.0F, 0.0F)).normalize(),
                back.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).normalize());
    }
}
