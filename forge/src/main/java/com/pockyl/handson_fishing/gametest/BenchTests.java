package com.pockyl.handson_fishing.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.hands.RodBench;
import com.pockyl.handson_fishing.hands.RodBench.Hung;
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
    /** The top of the tallest reel's drum in the hand, along the rod. */
    private static final float REEL_TOP = 14.0F;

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

    /** What hangs from the line hangs ahead of the reel, a hand's breadth apart, under the blank and never through it. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void rigHangsWithinReach(GameTestHelper helper) {
        Hung[] order = {Hung.BAIT, Hung.HOOK, Hung.FLOAT};
        float before = REEL_TOP;
        for (Hung hung : order) {
            float apart = (hung.along() - before) / METRE;
            check(helper, hung == Hung.BAIT ? apart > 0.05F : apart > 0.1F && apart < 0.16F, hung + " hangs " + apart + " m from the one before");
            float fromHand = (hung.along() - RodGrip.GRIP_Y) / METRE;
            check(helper, fromHand < 0.65F, hung + " hangs " + fromHand + " m from the rod's hand");
            before = hung.along();
        }
        // However the wrist is turned, down to a rod held upright.
        for (int roll = 0; roll < 360; roll += 15) {
            for (float level : new float[] {1.0F, 0.8F, 0.4F, 0.0F}) {
                double at = Math.toRadians(roll);
                Vector3f down = new Vector3f((float) Math.sin(at) * level, -(float) Math.sqrt(1.0F - level * level), (float) Math.cos(at) * level);
                Vector3f side = RodBench.side(down);
                check(helper, Math.abs(side.length() - 1.0F) < 1.0E-4F && side.y == 0.0F, "the threads leave the blank to a side, not " + side);
                Vector3f from = RodBench.keeper(Hung.HOOK.along(), side);
                for (float way = 0.0F; way <= 1.0F; way += 0.1F) {
                    float off = RodBench.fromBlank(new Vector3f(down).mul(RodBench.THREAD * way).add(from));
                    check(helper, off > 1.3F, "the thread hangs through the blank (" + off + " px) at a roll of " + roll + ", level " + level);
                }
            }
        }
        check(helper, RodBench.side(new Vector3f(0.0F, 0.0F, -1.0F)).x < -0.4F, "with the reel under the rod they hang to the free hand's side");
        helper.succeed();
    }

    /** The hand has the nearest part, none that is not there, and the bare rod only by its handle, its reel and its blank. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void handIsAtTheNearestPart(GameTestHelper helper) {
        Vector3fc[] places = {new Vector3f(8.0F, 10.0F, 4.0F), null, new Vector3f(6.0F, 19.0F, 2.0F), new Vector3f(6.0F, 22.8F, 2.0F)};
        float[] radii = {3.0F, 3.0F, 1.5F, 2.2F};
        float reach = 0.09F * METRE;
        check(helper, RodBench.nearest(new Vector3f(6.0F, 19.4F, 1.0F), places, radii, reach) == 2, "at the hook");
        check(helper, RodBench.nearest(new Vector3f(6.0F, 21.9F, 2.0F), places, radii, reach) == 3, "at the float");
        check(helper, RodBench.nearest(new Vector3f(8.0F, 11.0F, 1.0F), places, radii, reach) == 0, "at the reel, not at the line that is not on");
        check(helper, RodBench.nearest(new Vector3f(8.0F, 2.0F, 8.0F), places, radii, reach) == -1, "at the butt there is no part");
        check(helper, RodBench.atRod(new Vector3f(8.0F, 2.0F, 9.0F), true, METRE), "the handle behind the hand is the rod");
        check(helper, RodBench.atRod(new Vector3f(4.0F, 10.0F, 2.0F), true, METRE), "the crank is the rod's");
        check(helper, !RodBench.atRod(new Vector3f(3.0F, 10.0F, 0.0F), false, METRE), "without a reel there is nothing to take there");
        check(helper, !RodBench.atRod(new Vector3f(8.0F, 28.0F, 8.0F), true, METRE), "the tip is no place to take it up");
        check(helper, !RodBench.atRod(new Vector3f(8.0F + 0.3F * METRE, 12.0F, 8.0F), true, METRE), "nor is a hand 30 cm off");
        helper.succeed();
    }
}
