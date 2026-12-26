package com.pockyl.handson_fishing.gametest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Release;
import com.pockyl.handson_fishing.hands.HandsNetwork;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.Cast;
import com.pockyl.handson_fishing.tackle.CastFlight;
import com.pockyl.handson_fishing.tackle.FishFight;
import com.pockyl.handson_fishing.tackle.HandRules;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.Arrays;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * What the server makes of tracked hands ({@link HandRules}): a swing casts where it went and no further than a use can, a lift
 * strikes, the crank is worth its share of a held use, a sweep of the rod turns a fish, the catch waits for the hand and may be let go
 * again once; and nothing comes of a message that does not fit or holds nonsense.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HandRulesTests {
    private static final Vec3 AT_THE_EYES = Vec3.ZERO;
    private static final float[] NO_NUMBERS = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY};

    private HandRulesTests() {
    }

    /** The line flies at once the way it was swung, whatever the look, from the tip as drawn; a pole's stays tied to its tip. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void handCastFliesItsWay(GameTestHelper helper) {
        Player player = aloft(helper, true);
        Vec3 tip = new Vec3(0.4D, 0.9D, 1.1D);
        check(helper, HandRules.cast(player, player.getYRot() + 70.0F, 1.0F, tip), "the swing casts");
        TackleEntity tackle = AnglerLink.of(player);
        check(helper, tackle != null && tackle.state() == TackleState.FLIGHT, "with no swing back");
        CastFlight.Launch launch = tackle.flight().launch();
        check(helper, launch.start().distanceTo(player.getEyePosition().add(tip)) < 1.0E-3D, "from the tip: " + launch.start());
        check(helper, Math.abs(Mth.wrapDegrees(heading(launch.velocity()) - player.getYRot() - 70.0F)) < 3.0F,
                "the way it was swung: " + heading(launch.velocity()));
        tackle.discard();

        Player poled = aloft(helper, false);
        check(helper, HandRules.cast(poled, poled.getYRot() - 90.0F, 1.0F, new Vec3(1.0D, 0.6D, 0.4D)), "a pole casts");
        TackleEntity floating = AnglerLink.of(poled);
        CastFlight flight = floating.flight();
        Vec3 tether = flight.launch().tether();
        check(helper, tether != null && tether.x > poled.getX() + 1.0D, "a pole is held out the way it was swung: " + tether);
        CastFlight flown = new CastFlight(flight.launch());
        for (int i = 0; i < 40; i++) {
            flown.step();
            check(helper, flown.position().distanceTo(tether) <= Cast.POLE_LINE + 1.0E-3D, "and its line holds: " + flown.position());
        }
        floating.discard();
        helper.succeed();
    }

    /** However hard the hand swings, and however far out it holds the tip, the float lands no further out than a full mouse cast's. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void handCastGoesNoFurther(GameTestHelper helper) {
        Player mouse = aloft(helper, true);
        // Looking up a little, as whoever wants to throw far does.
        mouse.setXRot(-20.0F);
        mouse.getMainHandItem().use(helper.getLevel(), mouse, InteractionHand.MAIN_HAND);
        TackleEntity charged = AnglerLink.of(mouse);
        check(helper, charged != null, "a held use casts");
        helper.runAfterDelay(Cast.REEL_WIND_UP + Cast.CHARGE_FULL + 1, mouse::stopUsingItem);
        double[] best = {0.0D};
        helper.onEachTick(() -> {
            if (best[0] == 0.0D && !charged.winding()) {
                best[0] = furthest(mouse, charged);
                charged.discard();
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(best[0] > 0.0D, "the mouse's cast has not left yet");
            for (int i = 0; i < 10; i++) {
                Player player = aloft(helper, true);
                check(helper, HandRules.cast(player, player.getYRot(), 99.0F, new Vec3(0.0D, 0.0D, 2.9D)), "a swing past all bounds");
                TackleEntity tackle = AnglerLink.of(player);
                double far = furthest(player, tackle);
                tackle.discard();
                // Vanilla's throw is a little random; the tip was 2.6 blocks nearer to where the float goes.
                check(helper, far < best[0] * 1.06D + 2.6D && far <= Cast.REEL_LINE + 0.35D, "flies " + far + " against " + best[0]);
                check(helper, HandRules.cast(player, player.getYRot(), -5.0F, AT_THE_EYES), "a weak one still casts");
                TackleEntity weak = AnglerLink.of(player);
                double near = furthest(player, weak);
                weak.discard();
                check(helper, near > 1.5D && near < far * 0.45D, "a weak swing falls short, not at the feet: " + near);
            }
        });
    }

    /**
     * The harder the swing the further it lands, evenly and over more than three times the way, on a slow rod and a quick one; right after
     * a line came in as well. A pole's stays within its line.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void strengthIsTheWay(GameTestHelper helper) {
        for (RodMaterial material : new RodMaterial[] {RodMaterial.WOODEN, RodMaterial.NEPTUNIUM}) {
            double before = 0.0D;
            double first = 0.0D;
            StringBuilder all = new StringBuilder(material + " rod:");
            for (int tenth = 0; tenth <= 10; tenth++) {
                Player player = aloft(helper, true);
                player.setItemInHand(InteractionHand.MAIN_HAND, Anglers.rod(material, true, true));
                double way = lands(helper, player, tenth / 10.0F);
                all.append(String.format(java.util.Locale.ROOT, " %.1f", way));
                check(helper, way > before + 0.6D, "a tenth harder is further: " + all);
                before = way;
                first = first == 0.0D ? way : first;
            }
            HandsOnFishing.LOGGER.info("Blocks from the angler by a cast's power, {}", all);
            check(helper, before > 3.0D * first && before <= Cast.REEL_LINE + 0.35D, "gentle and hard: " + all);
        }
        Player quick = aloft(helper, true);
        double full = lands(helper, quick, 1.0F);
        check(helper, Math.abs(lands(helper, quick, 1.0F) / full - 1.0D) < 0.05D, "right after the last one as far");
        Player poled = aloft(helper, false);
        double near = lands(helper, poled, 0.0F);
        double far = lands(helper, poled, 1.0F);
        check(helper, near < far - 0.3D && far < 1.2D + Cast.HAND_POLE_LINE + 0.1D, "a pole's rig drops within its line: " + near + ", " + far);
        helper.succeed();
    }

    /** Where a cast of that power comes down on water by the angler's feet; it is taken back at once. */
    private static double lands(GameTestHelper helper, Player player, float power) {
        check(helper, HandRules.cast(player, player.getYRot(), power, new Vec3(0.0D, -0.1D, 1.2D)), "a swing casts");
        TackleEntity tackle = AnglerLink.of(player);
        CastFlight flight = new CastFlight(tackle.flight().launch());
        while (flight.position().y > player.getY() - 0.15D && flight.age() < 200) {
            flight.step();
        }
        tackle.discard();
        return flight.position().subtract(player.position()).horizontalDistance();
    }

    /** A tip beyond reach, behind a wall or nowhere: the line leaves from the eyes, as a use's does. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void tipOutOfReachCastsFromTheEyes(GameTestHelper helper) {
        for (Vec3 tip : List.of(new Vec3(0.0D, 0.0D, HandRules.TIP_REACH + 0.2D), new Vec3(Double.NaN, 0.0D, 0.0D),
                new Vec3(0.0D, Double.POSITIVE_INFINITY, 0.0D))) {
            Player player = aloft(helper, true);
            check(helper, HandRules.cast(player, 0.0F, 1.0F, tip), "it still casts");
            fromTheEyes(helper, player, "a tip at " + tip);
        }
        Player player = aloft(helper, true);
        BlockPos wall = BlockPos.containing(player.getEyePosition().add(0.0D, 0.0D, 1.2D));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        check(helper, HandRules.cast(player, 180.0F, 1.0F, new Vec3(0.0D, 0.0D, 2.4D)), "before a wall it casts");
        fromTheEyes(helper, player, "a tip through a wall");
        helper.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    /** A swing made while use is held flies the line that already waits on the rod: one line, and the charge counts for nothing. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void swingLetsAHeldLineFly(GameTestHelper helper) {
        Player player = aloft(helper, true);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        TackleEntity waiting = AnglerLink.of(player);
        helper.runAfterDelay(Cast.REEL_WIND_UP + Cast.CHARGE_FULL + 1, () -> {
            check(helper, waiting != null && waiting.winding(), "held, it waits on the rod");
            check(helper, HandRules.cast(player, 90.0F, 1.0F, AT_THE_EYES), "the swing casts it");
            check(helper, AnglerLink.of(player) == waiting && waiting.state() == TackleState.FLIGHT, "the same line");
            double speed = waiting.flight().launch().velocity().length();
            Player clicked = aloft(helper, true);
            check(helper, HandRules.cast(clicked, 90.0F, 1.0F, AT_THE_EYES), "another casts");
            TackleEntity plain = AnglerLink.of(clicked);
            double usual = plain.flight().launch().velocity().length();
            check(helper, Math.abs(speed / usual - 1.0D) < 0.08D, "as hard as swung, no charge added: " + speed + " against " + usual);
            check(helper, !HandRules.cast(player, 0.0F, 1.0F, AT_THE_EYES) && AnglerLink.of(player) == waiting
                    && waiting.state() == TackleState.FLIGHT, "with the line out a swing casts no second one");
            waiting.discard();
            plain.discard();
            helper.succeed();
        });
    }

    /** No rod, no line on it, nobody to swing it, a world of nonsense: no cast, and nothing breaks. A finished one counts as a use. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void nonsenseCastsNothing(GameTestHelper helper) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        check(helper, !HandRules.cast(player, 0.0F, 1.0F, AT_THE_EYES), "no rod, no cast");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FishingItems.ROD.get()));
        check(helper, !HandRules.cast(player, 0.0F, 1.0F, AT_THE_EYES), "no line on the rod, no cast");
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        for (float none : NO_NUMBERS) {
            check(helper, !HandRules.cast(player, none, 1.0F, AT_THE_EYES) && !HandRules.cast(player, none, 1.0F, AT_THE_EYES)
                    && !HandRules.cast(player, 0.0F, none, AT_THE_EYES), "a cast by no number: " + none);
        }
        check(helper, !HandRules.lift(player) && !HandRules.take(player) && !HandRules.work(player, 0.0F, 1.0F, true, Anglers.TIP)
                && !Release.letGo(player, new Vec3(0.0D, -1.0D, 1.0D)), "nothing is out: nothing to strike, reel, take or let go");
        check(helper, AnglerLink.of(player) == null, "no line went out");
        FriendlyByteBuf cut = new FriendlyByteBuf(Unpooled.buffer());
        cut.writeFloat(12.0F);
        HandsNetwork.Cast read = HandsNetwork.Cast.read(cut);
        check(helper, read.yaw() == 12.0F && !HandRules.cast(player, read.yaw(), read.power(), read.start()),
                "a message cut short casts nothing: " + read);
        check(helper, Float.isNaN(HandsNetwork.HandWork.read(cut).share()) && Double.isNaN(HandsNetwork.LetGo.read(cut).at().x),
                "and is read without a fault");
        int before = player.getStats().getValue(Stats.ITEM_USED.get(rod.getItem()));
        check(helper, HandRules.cast(player, 1.0E30F, Float.MAX_VALUE, new Vec3(1.0E30D, 0.0D, 0.0D)), "huge numbers do");
        TackleEntity tackle = AnglerLink.of(player);
        double speed = tackle.flight().launch().velocity().length();
        // As a use at its full charge throws: under 1.65 blocks a tick before the rod's own cast.
        check(helper, speed > 0.5D && speed < 1.65D * Cast.REEL_CAST * (1.0D + Cast.CHARGE_BONUS) * tackle.stats().cast(),
                "as a full use: " + speed);
        check(helper, player.getStats().getValue(Stats.ITEM_USED.get(rod.getItem())) == before + 1, "counted as a use of the rod");
        tackle.discard();
        leave(helper, player);
        helper.succeed();
    }

    /** The bait in the other hand goes on the hook with a cast by hand as with a click. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void handCastTakesTheBait(GameTestHelper helper) {
        Player player = aloft(helper, true);
        hooked(player);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BREAD, 3));
        check(helper, HandRules.cast(player, 0.0F, 1.0F, AT_THE_EYES), "it casts");
        TackleEntity tackle = AnglerLink.of(player);
        check(helper, tackle.baited() && player.getOffhandItem().getCount() < 3, "with the bread from the other hand on the hook");
        tackle.discard();
        Player clicked = aloft(helper, true);
        hooked(clicked);
        clicked.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BREAD, 3));
        clicked.getMainHandItem().use(helper.getLevel(), clicked, InteractionHand.MAIN_HAND);
        TackleEntity usual = AnglerLink.of(clicked);
        check(helper, usual != null && clicked.getOffhandItem().getCount() == player.getOffhandItem().getCount(), "as by a click");
        usual.discard();
        helper.succeed();
    }

    /** A lift hooks what takes the bait; while nothing is there it does nothing, and never takes the line back as a click would. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void liftHooksTheTake(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false);
        TackleEntity tackle = angler.tackle();
        check(helper, !HandRules.lift(angler.player()) && !tackle.isRemoved() && tackle.state() == TackleState.WAIT,
                "a lift over quiet water: " + tackle.state());
        helper.runAfterDelay(5, tackle.onLine()::arrive);
        boolean[] struck = {false};
        helper.onEachTick(() -> {
            if (tackle.state() == TackleState.TAKE && !struck[0]) {
                struck[0] = HandRules.lift(angler.player());
                check(helper, struck[0] && tackle.state() == TackleState.FIGHT && tackle.onLine().fight() != null,
                        "the lift hooks it: " + tackle.state());
                check(helper, !HandRules.lift(angler.player()), "in the fight a lift strikes nothing");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(struck[0], "no take yet: " + tackle.state());
            angler.leave(helper);
        });
    }

    /** A tired fish at the surface waits there while the crank rests, and a lift of the rod hoists it out. */
    @GameTest(template = "pool", timeoutTicks = 1600)
    public static void liftHoistsTheTiredFish(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        TackleEntity tackle = angler.tackle();
        helper.runAfterDelay(5, tackle.onLine()::arrive);
        int[] rests = {0};
        boolean[] hoisted = {false};
        helper.onEachTick(() -> {
            TackleState state = tackle.state();
            if (hoisted[0] || tackle.isRemoved()) {
                return;
            }
            if (state == TackleState.TAKE || state == TackleState.NIBBLE) {
                HandRules.lift(angler.player());
            } else if (state == TackleState.FIGHT && tackle.surfaced()) {
                if (++rests[0] == 60) {
                    check(helper, HandRules.lift(angler.player()), "the lift is heard");
                }
            } else if (state == TackleState.FIGHT && !tackle.onLine().fight().locked()) {
                HandRules.work(angler.player(), 0.0F, 1.0F, false, Anglers.TIP);
            }
            if (state == TackleState.LIFT) {
                check(helper, rests[0] >= 60, "it stays in the water while nothing is done: " + rests[0]);
                hoisted[0] = true;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(hoisted[0], "not out yet: " + tackle.state());
            angler.leave(helper);
        });
    }

    /** A spoon cranked by hand is hunted as one reeled by the button, and a lift hooks the fish that grabs it. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void liftHooksTheSpoonsFish(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, false);
        RodData.setLure(rod, FishingItems.IRON_SPOON.get().getDefaultInstance());
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        TackleEntity tackle = TackleEntity.placed(player, rod, helper.absoluteVec(new Vec3(5.5D, 1.95D, 7.5D)), TackleState.SPOON);
        tackle.onLine().eager();
        tackle.onLine().trusting();
        helper.onEachTick(() -> {
            if (tackle.isRemoved()) {
                helper.fail("the spoon came in with no fish: " + tackle.state());
            } else if (tackle.state() == TackleState.HIT) {
                check(helper, HandRules.lift(player) && tackle.state() == TackleState.FIGHT, "the lift hooks it: " + tackle.state());
            } else if (tackle.state() != TackleState.FIGHT) {
                HandRules.work(player, 0.0F, 1.0F, false, Anglers.TIP);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(tackle.state() == TackleState.FIGHT, "nothing hooked yet: " + tackle.state());
            tackle.discard();
        });
    }

    /**
     * An empty line comes in by the crank's share: turned calmly about as fast as with use held, turned half as fast half as far; the
     * button adds nothing to it and alone is worth nothing. A barely moved crank brings in nothing, and one that falls silent stops.
     */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void crankReelsItsShare(GameTestHelper helper) {
        Anglers.pour(helper);
        // The first is a mouse's, of whom no hands are heard.
        float[] shares = {0.0F, 1.0F, 0.5F, 0.5F, 7.0F, 0.1F, Float.NaN, 0.0F};
        boolean[] uses = {true, false, false, true, false, false, false, true};
        Player[] players = new Player[shares.length];
        TackleEntity[] tackles = new TackleEntity[shares.length];
        double[] from = new double[shares.length];
        for (int i = 0; i < shares.length; i++) {
            players[i] = Anglers.onBank(helper, false);
            Vec3 bank = helper.absoluteVec(new Vec3(2.0D + i, 2.0D, 0.5D));
            players[i].moveTo(bank.x, bank.y, bank.z, 0.0F, 30.0F);
            ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
            players[i].setItemInHand(InteractionHand.MAIN_HAND, rod);
            tackles[i] = TackleEntity.placed(players[i], rod, helper.absoluteVec(new Vec3(2.0D + i, 1.85D, 7.5D)), TackleState.WAIT);
        }
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            for (int i = 0; i < shares.length; i++) {
                if (tick[0] == 5) {
                    from[i] = tackles[i].getZ();
                }
                if (tick[0] >= 5 && tick[0] < 21) {
                    if (i > 0) {
                        HandRules.work(players[i], 0.0F, shares[i], false, Anglers.TIP);
                    }
                    if (uses[i]) {
                        tackles[i].use(players[i]);
                    }
                    if (tick[0] == 10) {
                        float worth = i == 0 ? 1.0F : shares[i] == 0.1F || Float.isNaN(shares[i]) ? 0.0F : Math.min(1.0F, shares[i]);
                        check(helper, tackles[i].reelShare() == worth, "worth " + worth + ": " + tackles[i].reelShare());
                    }
                }
            }
        });
        helper.runAfterDelay(21, () -> {
            double[] in = new double[shares.length];
            for (int i = 0; i < shares.length; i++) {
                in[i] = from[i] - tackles[i].getZ();
            }
            String all = Arrays.toString(in);
            check(helper, in[0] > 1.0D && Math.abs(in[1] / in[0] - 1.0D) < 0.2D, "a calm turn as a held use: " + all);
            check(helper, in[2] / in[0] > 0.35D && in[2] / in[0] < 0.65D, "half as fast, half as far: " + all);
            check(helper, Math.abs(in[3] - in[2]) < 0.2D, "the button adds nothing to the crank: " + all);
            check(helper, Math.abs(in[4] - in[1]) < 0.2D, "never faster than a calm turn: " + all);
            check(helper, Math.abs(in[5]) < 0.3D && Math.abs(in[6]) < 0.3D && Math.abs(in[7]) < 0.3D, "no turn, no line in: " + all);
        });
        helper.runAfterDelay(32, () -> {
            for (TackleEntity tackle : tackles) {
                check(helper, tackle.isRemoved() || tackle.reelShare() == 0.0F, "a silent crank stands: " + tackle.reelShare());
                tackle.discard();
            }
            helper.succeed();
        });
    }

    /** A float lying on land comes in when the crank is turned a while, as it does on a click; a touch of the crank leaves it. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void crankBringsInALineOnLand(GameTestHelper helper) {
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        TackleEntity tackle = TackleEntity.placed(player, rod, helper.absoluteVec(new Vec3(1.5D, 3.0D, 1.5D)), TackleState.GROUND);
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] <= 2 || tick[0] >= 20) {
                HandRules.work(player, 0.0F, 0.6F, false, Anglers.TIP);
            }
            if (tick[0] == 19) {
                check(helper, !tackle.isRemoved(), "a touch of the crank leaves the line out");
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(tackle.isRemoved(), "still lying there"));
    }

    /**
     * The fight at half a turn against a mouse player who holds the button half the time, both easing off while the drag slips: a fish
     * is tired out in about the same time, and as rarely lost. A whole turn is a held button to the last number.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void halfATurnFightsAsHalfTheTime(GameTestHelper helper) {
        for (int power = 1; power <= 4; power++) {
            double crank = 0.0D;
            double button = 0.0D;
            int crankLost = 0;
            int buttonLost = 0;
            for (int seed = 0; seed < 40; seed++) {
                int cranked = fight(power, seed, 0.5F, 1);
                int pressed = fight(power, seed, 1.0F, 10);
                crankLost += cranked < 0 ? 1 : 0;
                buttonLost += pressed < 0 ? 1 : 0;
                crank += Math.abs(cranked);
                button += Math.abs(pressed);
            }
            double ratio = crank / button;
            check(helper, ratio > 0.7D && ratio < 1.3D, "a fish of power " + power + " tires in " + ratio + " of the time by the crank");
            check(helper, crankLost <= buttonLost + 6, "and is lost no more: " + crankLost + " against " + buttonLost + " of 40");
        }
        RandomSource one = RandomSource.create(9L);
        RandomSource two = RandomSource.create(9L);
        FishFight held = new FishFight(3, 2, 1.0F, false, one);
        FishFight turned = new FishFight(3, 2, 1.0F, false, two);
        for (int i = 0; i < 600; i++) {
            boolean reels = i % 50 < 35;
            held.tick(reels, one);
            turned.tick(reels ? 1.0F : 0.0F, two);
            check(helper, held.tension() == turned.tension() && held.stamina() == turned.stamina() && held.locked() == turned.locked()
                    && held.escape() == turned.escape(), "a calm turn is a held button, tick " + i);
        }
        helper.succeed();
    }

    /** A running fish is turned by the rod swept over, however the head turns meanwhile. */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void sweptRodTurnsFish(GameTestHelper helper) {
        sweep(helper, true);
    }

    /** With the rod held still the angler's look, which wanders in a headset, sweeps nothing. */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void lookSweepsNothingInHands(GameTestHelper helper) {
        sweep(helper, false);
    }

    private static void sweep(GameTestHelper helper, boolean rod) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false);
        TackleEntity tackle = angler.tackle();
        Player player = angler.player();
        int[] tick = {0};
        boolean[] turned = {false};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 5) {
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
                tackle.onLine().fight().sideRunNow(1, helper.getLevel().getRandom());
            }
            FishFight fight = tackle.onLine().fight();
            if (tick[0] < 5 || fight == null || turned[0]) {
                return;
            }
            turned[0] = tick[0] > 6 && fight.side() == 0;
            // The rod in jerks, as messages come: 12 degrees every third tick, the head the other way; or only the head, against the fish.
            HandRules.work(player, rod ? -4.0F * (tick[0] / 3 * 3) : 20.0F, 0.0F, false, Anglers.TIP);
            player.setYRot(player.getYRot() + (rod ? 5.0F : -4.0F));
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(rod ? turned[0] : tick[0] >= 30, "not yet: " + tick[0]);
            check(helper, rod ? tick[0] < 45 : !turned[0], rod ? "turned within its run: " + tick[0] : "the look alone turned it");
            angler.leave(helper);
        });
    }

    /** The catch hangs for the hand that said it comes, far longer than for a mouse, and is landed as the hand closes on it. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void catchWaitsForTheHand(GameTestHelper helper) {
        lifted(helper, Items.COD, true, (angler, hung) -> {
            if (hung == 100) {
                check(helper, !angler.tackle().isRemoved(), "it still hangs, five seconds on");
                check(helper, HandRules.take(angler.player()) && !HandRules.take(angler.player()), "the hand takes it, once");
            }
            return hung > 100 && hung <= 102;
        });
    }

    /** Nobody takes it: after ten seconds it is landed as ever. */
    @GameTest(template = "pool", timeoutTicks = 280)
    public static void catchWaitsNotForever(GameTestHelper helper) {
        lifted(helper, Items.COD, true, (angler, hung) -> hung >= 200 && hung <= 215);
    }

    /** No button takes the catch that hangs for the hand, held or pressed anew. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void useTakesNoWaitingCatch(GameTestHelper helper) {
        lifted(helper, Items.COD, true, (angler, hung) -> {
            if (hung <= 40 && hung % 4 == 0 || hung == 60) {
                angler.use();
            }
            if (hung == 80) {
                check(helper, !angler.tackle().isRemoved(), "a button took it");
                HandRules.take(angler.player());
            }
            return hung >= 80 && hung <= 82;
        });
    }

    /** Without a hand announced nothing waits, and a take takes nothing. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void catchLandsAsEverWithoutHands(GameTestHelper helper) {
        lifted(helper, Items.COD, false, (angler, hung) -> {
            check(helper, angler.tackle().isRemoved() || !HandRules.take(angler.player()), "a take nobody announced");
            return hung < 150;
        });
    }

    /** Taken by hand, the fish may be let go into the water from that hand: one leaves the inventory, one swims, and only once. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void handLetsTheFishGo(GameTestHelper helper) {
        Anglers.Out angler = taken(helper, Items.COD);
        ServerPlayer player = (ServerPlayer) angler.player();
        helper.runAfterDelay(30, () -> {
            check(helper, angler.tackle().isRemoved() && count(player, Items.COD) == 1, "it was landed: " + count(player, Items.COD));
            Vec3 water = helper.absoluteVec(new Vec3(5.5D, 1.9D, 2.5D)).subtract(player.getEyePosition());
            check(helper, Release.letGo(player, water), "over the water the hand lets it go");
            check(helper, count(player, Items.COD) == 0 && cods(helper) == 1, "one gone, one swims: " + cods(helper));
            player.getInventory().add(new ItemStack(Items.COD));
            check(helper, !Release.letGo(player, water) && count(player, Items.COD) == 1 && cods(helper) == 1, "never twice");
            angler.leave(helper);
            helper.succeed();
        });
    }

    /** The catch gone from the inventory, put somewhere else than over water, or no fish at all: nothing swims off, nothing is lost. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void nothingToLetGo(GameTestHelper helper) {
        Anglers.Out angler = taken(helper, Items.COD);
        ServerPlayer player = (ServerPlayer) angler.player();
        helper.runAfterDelay(30, () -> {
            check(helper, count(player, Items.COD) == 1, "it was landed");
            Vec3 water = helper.absoluteVec(new Vec3(5.5D, 1.9D, 2.5D)).subtract(player.getEyePosition());
            ItemStack rod = angler.rod().copy();
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.MAIN_HAND, rod);
            // The lake's own cod, which the layout may have put here: only what this hand lets go is counted.
            Anglers.clearFish(helper);
            int before = cods(helper);
            check(helper, before == 0, "no other cod about before: " + before);
            check(helper, !Release.letGo(player, water) && cods(helper) == 0, "dropped meanwhile, it cannot swim off as well");
            for (Vec3 at : List.of(new Vec3(0.0D, 3.0D, 0.0D), water.scale(20.0D), new Vec3(Double.NaN, 0.0D, 0.0D), Vec3.ZERO)) {
                ItemStack fish = new ItemStack(Items.COD);
                Release.inHand(player, fish, null);
                player.getInventory().add(fish);
                check(helper, !Release.letGo(player, at) && count(player, Items.COD) == 1 && cods(helper) == 0, "no water at " + at);
                player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Items.COD), -1, player.inventoryMenu.getCraftSlots());
            }
            ItemStack boot = new ItemStack(Items.LEATHER_BOOTS);
            Release.inHand(player, boot, null);
            player.getInventory().add(boot);
            check(helper, !Release.letGo(player, water) && count(player, Items.LEATHER_BOOTS) == 1, "a boot does not swim");
            angler.leave(helper);
            helper.succeed();
        });
    }

    // ---- Helpers ----

    /** What the test does each tick the catch hangs or has hung, {@code hung} ticks after the lift; true when it may be landed now. */
    private interface Hanging {
        boolean mayLand(Anglers.Out angler, int hung);
    }

    /** {@code kind} lifted out of the water, the hand announced or not, until it is landed. */
    private static void lifted(GameTestHelper helper, Item kind, boolean takes, Hanging hanging) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        TackleEntity tackle = angler.tackle();
        int[] tick = {0};
        boolean[] landed = {false};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 3) {
                // The button held from reeling the fish in.
                angler.use();
            }
            if (landed[0] || tick[0] < 5) {
                return;
            }
            if (tick[0] == 5) {
                tackle.onLine().hook(List.of(new ItemStack(kind)), angler.rod());
                tackle.to(TackleState.LIFT);
            }
            if (takes && tick[0] % 10 == 5) {
                HandRules.work(angler.player(), 0.0F, 0.0F, true, Anglers.TIP);
            }
            boolean may = hanging.mayLand(angler, tick[0] - 5);
            if (tackle.isRemoved()) {
                check(helper, may, "landed " + (tick[0] - 5) + " ticks after the lift");
                check(helper, count(angler.player(), kind) == 1, "one catch, in the inventory: " + count(angler.player(), kind));
                landed[0] = true;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(landed[0], "still hanging, " + (tick[0] - 5));
            angler.leave(helper);
        });
    }

    /** An angler whose hand takes {@code kind} off the hook at once: landed a moment later. */
    private static Anglers.Out taken(GameTestHelper helper, Item kind) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        angler.tackle().onLine().hook(List.of(new ItemStack(kind)), angler.rod());
        angler.tackle().to(TackleState.LIFT);
        HandRules.work(angler.player(), 0.0F, 0.0F, true, Anglers.TIP);
        check(helper, HandRules.take(angler.player()), "the hand closes on it while it swings in");
        return angler;
    }

    private static int count(Player player, Item kind) {
        return player.getInventory().countItem(kind);
    }

    private static int cods(GameTestHelper helper) {
        AABB pool = AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(1, -1, 1)), helper.absolutePos(new BlockPos(10, 3, 10)));
        return helper.getLevel().getEntitiesOfClass(Cod.class, pool).size();
    }

    /**
     * Ticks a fish of {@code power} takes to tire out, less than nothing when it got away: the reel turned by {@code turn} and let go
     * in turn every {@code spell} ticks (1: never let go), and let go while the drag slips.
     */
    private static int fight(int power, int seed, float turn, int spell) {
        RandomSource random = RandomSource.create(seed);
        FishFight fight = new FishFight(power, 2, 1.0F, false, random);
        for (int tick = 1; tick <= 6000; tick++) {
            boolean turns = !fight.locked() && (spell == 1 || tick / spell % 2 == 0);
            fight.tick(turns ? turn : 0.0F, random);
            if (fight.escape() != null) {
                return -tick;
            }
            if (fight.tired()) {
                return tick;
            }
        }
        return 6000;
    }

    /** Level blocks from the angler to where the float comes down to {@code tackle}'s height less three, by its curve alone. */
    private static double furthest(Player player, @Nullable TackleEntity tackle) {
        CastFlight.Launch launch = tackle.flight().launch();
        CastFlight flight = new CastFlight(launch);
        while (flight.position().y > player.getY() - 3.0D) {
            flight.step();
        }
        return flight.position().subtract(player.position()).horizontalDistance();
    }

    /** Only a hook takes bait. */
    private static void hooked(Player player) {
        RodTackle.slots(player.getMainHandItem()).setStackInSlot(RodSlots.HOOK, new ItemStack(FishingItems.IRON_HOOK.get()));
    }

    private static void fromTheEyes(GameTestHelper helper, Player player, String what) {
        TackleEntity tackle = AnglerLink.of(player);
        Vec3 start = tackle.flight().launch().start();
        check(helper, start.distanceTo(Cast.start(player)) < 1.0E-3D, what + ": from the eyes, not " + start);
        tackle.discard();
    }

    private static float heading(Vec3 way) {
        return (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    /** A player up in the air with a rigged rod, looking level: their casts meet nothing before the test takes them back. */
    private static Player aloft(GameTestHelper helper, boolean reel) {
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(1.5D, 6.0D, 1.5D));
        player.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, Anglers.rod(RodMaterial.WOODEN, reel, true));
        return player;
    }
}
