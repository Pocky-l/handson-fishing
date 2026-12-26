package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.client.journal.BookPlace;
import com.pockyl.handson_fishing.client.journal.BookPlace.Hand;
import com.pockyl.handson_fishing.client.journal.Calm;
import com.pockyl.handson_fishing.client.journal.WorkingHand;
import com.pockyl.handson_fishing.client.rod.PagePicture;

/** The journal hung in the air for tracked hands (VR): where it comes up, carried, handed over, sized, and which hand works it. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JournalHandTests {
    private static final Vec3 EYES = new Vec3(10.0, 65.0, 10.0);
    private static final int MAIN = 0;
    private static final int OFF = 1;

    private JournalHandTests() {
    }

    private static BookPlace hung() {
        BookPlace place = new BookPlace();
        Vec3 ahead = BookPlace.level(new Vec3(0.0, -0.4, 1.0), new Vec3(0.0, 1.0, 0.0));
        Vec3 at = BookPlace.before(EYES, ahead, 1.0F);
        place.hang(at, BookPlace.facing(at, EYES, ahead), 1.0F);
        return place;
    }

    private static Hand hand(Vec3 at, float yaw) {
        return new Hand(at, new Quaternionf().rotateY((float) Math.toRadians(yaw)));
    }

    /** It looks at the eyes, its head up, the left page at the player's left, and never comes up behind a wall. */
    @GameTest(template = "empty")
    public static void journalComesUpBeforeTheEyes(GameTestHelper helper) {
        BookPlace place = hung();
        Vector3f face = place.turn().transform(new Vector3f(0.0F, 1.0F, 0.0F));
        Vector3f head = place.turn().transform(new Vector3f(0.0F, 0.0F, 1.0F));
        Vector3f left = place.turn().transform(new Vector3f(1.0F, 0.0F, 0.0F));
        Vec3 toEyes = EYES.subtract(place.at()).normalize();
        helper.assertTrue(toEyes.dot(new Vec3(face)) > 0.999, "its face: " + face);
        helper.assertTrue(head.y > 0.9F, "its head: " + head);
        // Looking along +Z the left is +X.
        helper.assertTrue(left.x > 0.999F, "its left page: " + left);
        Vec3 near = BookPlace.nearer(EYES, place.at(), 0.5, 1.0F);
        helper.assertTrue(near.distanceTo(EYES) < 0.4, "before a wall: " + near);
        helper.assertTrue(BookPlace.nearer(EYES, place.at(), 9.0, 1.0F).equals(place.at()), "in the open");
        helper.succeed();
    }

    /** It goes with the hand from where that has it, stays where it is let go of, and goes over to the hand that is left. */
    @GameTest(template = "empty")
    public static void journalCarriedAndHandedOver(GameTestHelper helper) {
        BookPlace place = hung();
        Vec3 from = place.at();
        place.take(MAIN, hand(from.add(-0.25, 0.0, 0.0), 0.0F), null, 1.0F);
        place.carry(hand(from.add(0.75, 0.5, 0.0), 0.0F), null, 1.0F);
        helper.assertTrue(place.at().distanceTo(from.add(1.0, 0.5, 0.0)) < 1.0E-4, "with the hand: " + place.at());
        Vec3 held = place.at();
        Hand main = hand(held.add(-0.25, 0.0, 0.0), 0.0F);
        Hand off = hand(held.add(0.25, 0.0, 0.0), 30.0F);
        place.take(OFF, off, main, 1.0F);
        helper.assertTrue(place.isHeldBy(MAIN) && place.isHeldBy(OFF), "in both hands");
        place.carry(main, off, 1.0F);
        helper.assertTrue(place.at().distanceTo(held) < 1.0E-3 && Math.abs(place.size() - 1.0F) < 1.0E-3, "taking hold moves nothing: " + place.at());
        place.letGo(MAIN, off, 1.0F);
        helper.assertTrue(!place.isHeldBy(MAIN) && place.isHeldBy(OFF), "handed over");
        place.carry(null, hand(off.at().add(0.0, 0.0, 2.0), 30.0F), 1.0F);
        helper.assertTrue(place.at().distanceTo(held.add(0.0, 0.0, 2.0)) < 1.0E-3, "with the other hand: " + place.at());
        helper.assertTrue(!place.isLeftBehind(EYES.add(50.0, 0.0, 0.0), 1.0F), "never left behind in a hand");
        place.letGo(OFF, null, 1.0F);
        helper.assertTrue(place.isLeftBehind(EYES.add(50.0, 0.0, 0.0), 1.0F) && !place.isLeftBehind(place.at().add(4.0, 0.0, 0.0), 1.0F), "left behind");
        helper.succeed();
    }

    /** Both hands pull it bigger and push it smaller, within its limits; each goes on having the point it took. */
    @GameTest(template = "empty")
    public static void journalSizedByBothHands(GameTestHelper helper) {
        BookPlace place = hung();
        Vec3 middle = place.at();
        Hand main = hand(middle.add(-0.2, 0.0, 0.0), 0.0F);
        place.take(MAIN, main, null, 1.0F);
        place.take(OFF, hand(middle.add(0.2, 0.0, 0.0), 0.0F), main, 1.0F);
        place.carry(main, hand(middle.add(0.3, 0.0, 0.0), 0.0F), 1.0F);
        helper.assertTrue(Math.abs(place.size() - 1.25F) < 1.0E-3, "pulled: " + place.size());
        helper.assertTrue(place.at().distanceTo(middle.add(0.05, 0.0, 0.0)) < 1.0E-3, "between the hands: " + place.at());
        place.carry(main, hand(middle.add(3.0, 0.0, 0.0), 0.0F), 1.0F);
        helper.assertTrue(place.size() == BookPlace.MOST_SIZE, "at most: " + place.size());
        place.carry(main, hand(middle.add(-0.1, 0.0, 0.0), 0.0F), 1.0F);
        helper.assertTrue(place.size() == BookPlace.LEAST_SIZE, "at least: " + place.size());
        helper.succeed();
    }

    /** The hand that pressed last works the book, as long as it points at it. */
    @GameTest(template = "empty")
    public static void journalWorkedByOneHand(GameTestHelper helper) {
        WorkingHand worker = new WorkingHand();
        boolean[] none = {false, false};
        boolean[] both = {true, true};
        helper.assertTrue(worker.settle(none, none, none) == WorkingHand.NONE, "nobody");
        helper.assertTrue(worker.settle(both, none, none) == MAIN, "the main hand first");
        helper.assertTrue(worker.settle(both, new boolean[] {false, true}, new boolean[] {false, true}) == OFF, "the one that presses");
        helper.assertTrue(worker.settle(both, none, none) == OFF, "it keeps the book");
        helper.assertTrue(worker.settle(new boolean[] {true, false}, none, none) == MAIN, "until it points elsewhere");
        helper.succeed();
    }

    /** A rod pictured in the book hangs its line down the page, however the book is held; a rod in a scene is no picture. */
    @GameTest(template = "empty")
    public static void picturedRodHangsDownThePage(GameTestHelper helper) {
        Matrix4f icon = new Matrix4f().translate(0.1F, 0.0F, 0.0F).rotateXYZ(0.4F, -0.7F, 0.9F).scale(0.6F);
        PagePicture page = PagePicture.of(icon);
        for (int i = 0; i < 12; i++) {
            Matrix4f book = new Matrix4f().translate(3.0F, -2.0F, 5.0F).rotateXYZ(i * 0.7F, i * 1.1F, i * 0.3F).scale(0.01F + i * 0.01F);
            Matrix4f onPage = new Matrix4f(book).scale(44.0F, -44.0F, 0.5F).mul(icon);
            Matrix4f inScene = new Matrix4f(book).scale(44.0F, -44.0F, 44.0F).mul(icon);
            helper.assertTrue(PagePicture.pressed(onPage), "A rod on a page is a picture");
            helper.assertFalse(PagePicture.pressed(inScene), "A rod in a scene is a thing");
            Vector3f down = onPage.transformDirection(new Vector3f(page.down())).normalize();
            Vector3f pageDown = book.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
            helper.assertTrue(down.distance(pageDown) < 1.0E-3F, "The line hangs down the page, not " + down);
            Vector3f front = onPage.transformDirection(new Vector3f(page.front())).normalize();
            helper.assertTrue(front.distance(book.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).normalize()) < 1.0E-3F,
                    "The line is turned to the reader, not " + front);
        }
        helper.succeed();
    }

    /** Read, the open journal hardly moves: of the library's bob, sway and corner's lift only a breath is left, wherever it hangs. */
    @GameTest(template = "empty", batch = "journal_calm")
    public static void journalReadIsNearlyStill(GameTestHelper helper) {
        float degrees = (float) Math.toDegrees(1.0);
        for (float aside : new float[] {0.0F, 3.0F}) {
            Calm calm = new Calm();
            Quaternionf facing = new Quaternionf().rotationY(aside * 0.05F);
            float time = 0.0F;
            for (int frame = 0; frame < 1200; frame++) {
                float step = 1.0F / 60.0F;
                time += step;
                boolean lifted = frame >= 600;
                calm.step(step);
                float height = calm.height(aside, aside + (float) Math.sin(time * 1.3F) * 0.14F, 0.0F);
                helper.assertTrue(Math.abs(height - aside) < 0.011F, "it bobs by " + (height - aside));
                // As the library turns it: to the eyes from where it hangs, then the sway and the lift of the corner.
                Quaternionf asked = new Quaternionf(facing).mul(new Quaternionf().rotationYXZ(
                        (float) Math.toRadians(Math.cos(time * 0.7F) * 1.5F), (float) Math.toRadians(Math.sin(time * 0.9F) * 1.2F - (lifted ? 5.0F : 0.0F)),
                        (float) Math.toRadians(lifted ? -5.0F : 0.0F)));
                Vector3f given = asked.getEulerAnglesYXZ(new Vector3f()).mul(degrees);
                Vector3f turn = calm.turn(given.x, given.y, given.z).div(degrees);
                float off = new Quaternionf(facing).conjugate().mul(new Quaternionf().rotationYXZ(turn.y, turn.x, turn.z)).angle() * degrees;
                float most = !lifted ? 0.15F : aside == 0.0F ? 3.1F : 7.5F;
                helper.assertTrue(Math.min(off, 360.0F - off) < most, "it turns by " + off + " at " + aside);
            }
        }
        helper.succeed();
    }
}
