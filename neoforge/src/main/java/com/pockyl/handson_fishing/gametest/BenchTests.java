package com.pockyl.handson_fishing.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.hands.ButtonPress;
import com.pockyl.handson_fishing.hands.RodBench;
import com.pockyl.handson_fishing.hands.RodGrip;
import com.pockyl.handson_fishing.station.RodStation;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/** A rod built while it lies in a tracked hand (VR): where its scene lies, where its parts hang, which of them a hand is at. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BenchTests {
    /** Pixels of the rod in a metre at its size in the hand, and the size itself. */
    private static final float SIZE = 0.62F;
    private static final float METRE = 16.0F / SIZE;

    private BenchTests() {
    }

    /** The scene opens with its rod exactly where the hand had it, at any angle and size, in either hand. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void sceneLiesWhereTheRodWas(GameTestHelper helper) {
        for (float angle : new float[] {20.0F, -30.0F, 75.0F}) {
            for (float size : new float[] {SIZE, 0.3F, 1.2F}) {
                for (boolean left : new boolean[] {false, true}) {
                    Matrix4f held = RodGrip.matrix(left, angle, size);
                    Matrix4f scene = RodBench.onHand(angle, size).matrix().mul(RodBench.rodInScene(left));
                    for (Vector3f point : new Vector3f[] {new Vector3f(8.0F, RodGrip.GRIP_Y, 8.0F), new Vector3f(8.0F, 28.82F, 7.38F),
                            new Vector3f(5.0F, 10.0F, 2.0F)}) {
                        float off = held.transformPosition(new Vector3f(point)).distance(scene.transformPosition(new Vector3f(point)));
                        check(helper, off < 1.0E-4F, "the rod jumps by " + off + " blocks as its scene opens (angle " + angle + ", size " + size
                                + ", left " + left + ")");
                    }
                }
            }
        }
        helper.succeed();
    }

    /** The numbers the code has of the scene are the scene file's. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void sceneIsAsTheCodeHasIt(GameTestHelper helper) {
        JsonObject frame = null;
        try (InputStream in = BenchTests.class.getResourceAsStream("/assets/handson_fishing/diegesis/scenes/rod.json")) {
            JsonObject scene = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var node : scene.getAsJsonArray("nodes")) {
                if ("rod_frame".equals(node.getAsJsonObject().get("id").getAsString())) {
                    frame = node.getAsJsonObject();
                }
            }
        } catch (IOException e) {
            helper.fail("the rod's scene cannot be read: " + e);
        }
        check(helper, frame != null, "the scene has its rod_frame");
        JsonObject rod = frame.getAsJsonArray("children").get(0).getAsJsonObject();
        check(helper, "rod".equals(rod.get("id").getAsString()), "the rod is the frame's first child");
        same(helper, "rod_frame's place", frame.getAsJsonArray("pos"), RodBench.FRAME_AT);
        same(helper, "rod_frame's turn", frame.getAsJsonArray("rotation"), RodBench.FRAME_TURN);
        check(helper, frame.get("scale").getAsFloat() == RodBench.FRAME_SCALE, "rod_frame's scale");
        same(helper, "rod's place", rod.getAsJsonArray("pos"), new Vector3f());
        same(helper, "rod's turn", rod.getAsJsonArray("rotation"), new Vector3f(0.0F, RodStation.START_TURN, 0.0F));
        same(helper, "rod's anchor", rod.getAsJsonObject("visual").getAsJsonArray("anchor"), RodBench.ANCHOR);
        helper.succeed();
    }

    private static void same(GameTestHelper helper, String what, JsonArray file, Vector3fc code) {
        Vector3f there = new Vector3f(file.get(0).getAsFloat(), file.get(1).getAsFloat(), file.get(2).getAsFloat());
        check(helper, there.distance(code) < 1.0E-5F, what + " is " + there + " in the scene, " + code + " in the code");
    }

    /** Everything on the line hangs within the free hand's reach, far enough apart to take the right part, by any float. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void rigHangsWithinReach(GameTestHelper helper) {
        float ahead = (RodBench.leaves(new Vector3f(0.0F, 0.0F, -1.0F)) - RodGrip.GRIP_Y) / METRE;
        check(helper, ahead > 0.4F && ahead < 0.65F, "the line of a level rod hangs " + ahead + " m from the rod's hand");
        for (float floatBottom : new float[] {0.0F, 4.0F, 8.0F}) {
            // The middles of a float, a hook and a bait, from their ties.
            float hook = RodBench.THREAD + RodBench.toHook(floatBottom);
            float fromFloat = (hook + 1.0F - RodBench.THREAD - 2.0F) / METRE;
            float toBait = (RodBench.BAIT_LOWER + 2.3F - 1.0F) / METRE;
            check(helper, fromFloat > 0.15F, "the hook hangs " + fromFloat + " m under a float of " + floatBottom);
            check(helper, toBait > 0.1F, "the bait sits " + toBait + " m under the hook");
            check(helper, hook - RodBench.THREAD > floatBottom, "line shows between a float of " + floatBottom + " and the hook");
            check(helper, (hook + 4.5F) / METRE < 0.7F, "the end of the line hangs " + (hook + 4.5F) / METRE + " m under the rod");
        }
        helper.succeed();
    }

    /** However the wrist is turned, the line hangs neither through the blank nor through the reel under a raised rod. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void rigHangsClearOfTheRod(GameTestHelper helper) {
        float length = RodBench.THREAD + RodBench.toHook(4.0F) + 4.5F;
        for (int roll = 0; roll < 360; roll += 5) {
            for (int raised = -60; raised <= 90; raised += 2) {
                double at = Math.toRadians(roll);
                double up = Math.toRadians(raised);
                float level = (float) Math.cos(up);
                Vector3f down = new Vector3f((float) Math.sin(at) * level, -(float) Math.sin(up), -(float) Math.cos(at) * level);
                Vector3f side = RodBench.side(down);
                check(helper, Math.abs(side.length() - 1.0F) < 1.0E-4F && side.y == 0.0F, "the line leaves the blank to a side, not " + side);
                Vector3f from = RodBench.keeper(RodBench.leaves(down), RodBench.aside(down), side);
                for (float way = 0.0F; way <= 1.0F; way += 0.05F) {
                    Vector3f point = new Vector3f(down).mul(length * way).add(from);
                    float off = RodBench.fromBlank(point);
                    check(helper, off > 1.3F, "the line hangs through the blank (" + off + " px) at a roll of " + roll + ", raised " + raised);
                    // The reel's drum and body: about 4 px round its axle, 2 px to either side of the blank.
                    boolean inReel = Math.abs(point.x - RodGrip.AXIS) < 2.0F && Math.hypot(point.y - RodGrip.AXLE_Y, point.z - RodGrip.AXLE_Z) < 4.0D;
                    check(helper, !inReel, "the line hangs through the reel at " + point + ", a roll of " + roll + ", raised " + raised);
                }
            }
        }
        helper.succeed();
    }

    /** The hand has the nearest part, and none that is not there. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void handIsAtTheNearestPart(GameTestHelper helper) {
        Vector3fc[] places = {new Vector3f(8.0F, 10.0F, 4.0F), null, new Vector3f(6.0F, 19.0F, 2.0F), new Vector3f(6.0F, 22.8F, 2.0F)};
        float[] radii = {3.0F, 3.0F, 1.5F, 2.2F};
        float reach = 0.09F * METRE;
        check(helper, RodBench.nearest(new Vector3f(6.0F, 19.4F, 1.0F), places, radii, reach) == 2, "at the hook");
        check(helper, RodBench.nearest(new Vector3f(6.0F, 21.9F, 2.0F), places, radii, reach) == 3, "at the float");
        check(helper, RodBench.nearest(new Vector3f(8.0F, 11.0F, 1.0F), places, radii, reach) == 0, "at the reel, not at the line that is not on");
        check(helper, RodBench.nearest(new Vector3f(8.0F, 2.0F, 8.0F), places, radii, reach) == -1, "at the butt there is no part");
        helper.succeed();
    }

    /** Looks at the button {@code times} times, {@code passed} seconds apart, and tells the one thing it said. */
    private static ButtonPress.Said looks(GameTestHelper helper, ButtonPress press, boolean clicked, boolean down, double passed, int times) {
        ButtonPress.Said told = ButtonPress.Said.NOTHING;
        for (int i = 0; i < times; i++) {
            ButtonPress.Said said = press.look(clicked && i == 0, down, passed);
            check(helper, said == ButtonPress.Said.NOTHING || told == ButtonPress.Said.NOTHING, "one press said " + told + " and " + said);
            told = said == ButtonPress.Said.NOTHING ? told : said;
        }
        return told;
    }

    /** The inventory button: let go soon it is a short press, kept down a held one, each told once. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void buttonTellsShortFromHeld(GameTestHelper helper) {
        double frame = 1.0D / 90.0D;
        ButtonPress press = new ButtonPress();
        for (int again = 0; again < 3; again++) {
            check(helper, looks(helper, press, true, true, frame, 20) == ButtonPress.Said.NOTHING, "0.2 s down is nothing yet");
            check(helper, looks(helper, press, false, false, frame, 5) == ButtonPress.Said.SHORT, "let go after 0.2 s it is a short press");
        }
        check(helper, looks(helper, press, true, true, frame, 200) == ButtonPress.Said.HELD, "kept down it is a held one, once");
        check(helper, looks(helper, press, true, true, frame, 200) == ButtonPress.Said.NOTHING, "a key's repeats are no new press");
        check(helper, looks(helper, press, false, false, frame, 5) == ButtonPress.Said.NOTHING, "letting go of a held one says no more");
        check(helper, looks(helper, press, true, true, frame, 4) == ButtonPress.Said.NOTHING && press.waits(), "the next press counts from its own start");
        check(helper, looks(helper, press, false, false, frame, 1) == ButtonPress.Said.SHORT && !press.waits(), "and is a short one");
        helper.succeed();
    }

    /** A press is neither lost between two looks nor made long by a game that stood still, and one broken off says nothing. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void buttonLosesNoPress(GameTestHelper helper) {
        ButtonPress press = new ButtonPress();
        check(helper, press.look(true, false, 0.01D) == ButtonPress.Said.SHORT, "down and up between two looks is a short press");
        check(helper, press.look(false, false, 0.01D) == ButtonPress.Said.NOTHING, "told once");
        check(helper, press.look(true, true, 5.0D) == ButtonPress.Said.NOTHING, "the time before a press is none of it");
        check(helper, press.look(false, true, 3.0D) == ButtonPress.Said.NOTHING, "a game that stood still for 3 s held nothing");
        check(helper, press.look(false, false, 0.01D) == ButtonPress.Said.SHORT, "and the press is still a short one");
        press.look(true, true, 0.01D);
        press.forget();
        check(helper, looks(helper, press, false, true, 0.1D, 20) == ButtonPress.Said.NOTHING, "a press broken off by a screen says nothing, held on or not");
        check(helper, press.look(false, false, 0.01D) == ButtonPress.Said.NOTHING && !press.waits(), "nor as it is let go");
        helper.succeed();
    }
}
