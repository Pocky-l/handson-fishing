package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.Cod;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Release;
import com.pockyl.handson_fishing.hands.CatchReach;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.HandRules;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;
import java.util.function.Consumer;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The catch taken off the hook by a tracked hand (VR): there is always one of it, in the inventory, at the feet when that is full, or in
 * the water once it was let go, whatever the angler does between; and how it comes to the hand held out for it.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LandingTests {
    /** What hangs under the float's tie point to the catch's middle, a small fish's (blocks). */
    private static final double BELOW = 0.55D;

    private static final Vec3 HEAD = new Vec3(0.0D, 1.62D, 0.0D);

    private LandingTests() {
    }

    /** No room in the inventory: the fish lies at the feet, and the hand lets that very one go. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void fullInventoryLetsGoOfTheFishAtTheFeet(GameTestHelper helper) {
        landed(helper, Items.COD, true, true, player -> {
            check(helper, count(player, Items.COD) == 0 && lying(helper, Items.COD) == 1, "no room: it lies at the feet, " + lying(helper, Items.COD));
            check(helper, Release.letGo(player, water(helper, player)), "the hand lets go of the one at the feet");
            check(helper, lying(helper, Items.COD) == 0 && count(player, Items.COD) == 0 && cods(helper) == 1, "it swims, and lies there no more");
            check(helper, !Release.letGo(player, water(helper, player)) && cods(helper) == 1, "once");
        });
    }

    /** Picked up by somebody else meanwhile, the fish at the feet is theirs. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void takenFromTheFeetIsGone(GameTestHelper helper) {
        landed(helper, Items.COD, true, true, player -> {
            items(helper, Items.COD).forEach(ItemEntity::discard);
            check(helper, !Release.letGo(player, water(helper, player)) && cods(helper) == 0, "it cannot swim off as well");
        });
    }

    /** Dead, or thrown away, sold, put in a chest: there is nothing to let go. A boot at the feet stays there. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void nothingComesBackFromTheDead(GameTestHelper helper) {
        landed(helper, Items.COD, true, false, player -> {
            check(helper, count(player, Items.COD) == 1, "landed");
            player.setHealth(0.0F);
            check(helper, !Release.letGo(player, water(helper, player)) && cods(helper) == 0, "the dead let nothing go");
            player.setHealth(20.0F);
            check(helper, !Release.letGo(player, water(helper, player)) && count(player, Items.COD) == 1, "nor after: the hand is empty");
        });
    }

    @GameTest(template = "pool", timeoutTicks = 100)
    public static void bootAtTheFeetStays(GameTestHelper helper) {
        landed(helper, Items.LEATHER_BOOTS, true, true, player -> {
            check(helper, lying(helper, Items.LEATHER_BOOTS) == 1, "no room: it lies at the feet");
            check(helper, !Release.letGo(player, water(helper, player)) && lying(helper, Items.LEATHER_BOOTS) == 1, "a boot does not swim");
        });
    }

    /** One fish kept in the hand's time, the next one landed by the button: the hand holds neither, and lets go of neither. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void nextCatchEndsTheHandsHold(GameTestHelper helper) {
        landed(helper, Items.COD, false, false, player -> check(helper, !Release.letGo(player, water(helper, player)) && cods(helper) == 0
                && count(player, Items.COD) == 2, "two in the inventory, none in the hand: " + count(player, Items.COD)));
    }

    /** Standing back from the edge, the eyes do not see the water right under the hand held out over it: the fish goes in all the same. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void handOverTheEdgeReachesTheWater(GameTestHelper helper) {
        Anglers.pour(helper);
        Player player = Anglers.onBank(helper, false);
        // A ledge between the angler and the water, open past its edge.
        for (int x = 4; x <= 6; x++) {
            helper.setBlock(x, 2, 1, Blocks.STONE_SLAB);
        }
        Vec3 eyes = player.getEyePosition();
        Vec3 over = helper.absoluteVec(new Vec3(5.5D, 1.9D, 2.15D));
        Vec3 spot = Release.spot(helper.getLevel(), player, over.subtract(eyes));
        check(helper, spot != null && spot.subtract(over).horizontalDistance() < 0.05D, "right under the hand, not " + spot);
        Vec3 ledge = helper.absoluteVec(new Vec3(5.5D, 1.9D, 1.5D));
        check(helper, Release.spot(helper.getLevel(), player, ledge.subtract(eyes)) == null, "not through the ledge");
        for (int x = 4; x <= 6; x++) {
            for (int y = 2; y <= 4; y++) {
                helper.setBlock(x, y, 1, Blocks.STONE);
            }
        }
        check(helper, Release.spot(helper.getLevel(), player, over.subtract(eyes)) == null, "nor past a wall");
        helper.succeed();
    }

    // ---- The angler gone while it hangs ----

    /** Logged out with the catch in the air: it is saved with them, and nothing lies about. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void leavingTakesTheCatchAlong(GameTestHelper helper) {
        gone(helper, player -> helper.getLevel().getServer().getPlayerList().remove(player), player -> {
            check(helper, count(player, Items.COD) == 1 && lying(helper, Items.COD) == 0, "one, in the inventory: " + count(player, Items.COD));
            String saved = helper.getLevel().getServer().getPlayerList().loadPlayerData(new net.minecraft.server.players.NameAndId(player.getGameProfile()))
                    .map(Object::toString).orElse("");
            check(helper, saved.contains("minecraft:cod"), "and saved so: " + saved);
        });
    }

    /** Dead with the catch in the air: it lies where they died, and their journal has it. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void deathDropsTheCatch(GameTestHelper helper) {
        gone(helper, player -> {
            // Not kill(): nothing hurts a player whose client never said that it has loaded.
            player.setHealth(0.0F);
            player.die(helper.getLevel().damageSources().genericKill());
        }, player -> check(helper, !player.isAlive() && count(player, Items.COD) == 0
                && lying(helper, Items.COD) == 1, "one, where they died: " + lying(helper, Items.COD)));
    }

    /** Taken far off, further than any line reaches: it comes along. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void farOffTheCatchComesAlong(GameTestHelper helper) {
        gone(helper, player -> player.teleportTo(player.getX(), player.getY() + 80.0D, player.getZ()), player -> check(helper,
                count(player, Items.COD) == 1 && lying(helper, Items.COD) == 0, "one, in the inventory: " + count(player, Items.COD)));
    }

    /** Into another dimension: it comes along. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void otherDimensionTheCatchComesAlong(GameTestHelper helper) {
        gone(helper, player -> player.teleportTo(helper.getLevel().getServer().getLevel(Level.END), 500.5D, 100.0D, 500.5D, java.util.Set.of(), 0.0F, 0.0F, true),
                player -> check(helper, player.level() != helper.getLevel() && count(player, Items.COD) == 1 && lying(helper, Items.COD) == 0,
                        "one, in the inventory: " + count(player, Items.COD)));
    }

    /** Out of the End by its portal the old player is removed, alive, and the inventory copied to the new one: it is in there. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void endPortalTheCatchComesAlong(GameTestHelper helper) {
        gone(helper, player -> player.level().removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION), player ->
                check(helper, count(player, Items.COD) == 1 && lying(helper, Items.COD) == 0,
                        "one, in the inventory: " + count(player, Items.COD)));
    }

    /** A hand that closes on the catch at once has it when it has hung as long as any catch is looked at, no sooner. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void quickHandWaitsForTheCatchToHang(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        angler.tackle().onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
        angler.tackle().to(TackleState.LIFT);
        HandRules.work(angler.player(), 0.0F, 0.0F, true, Anglers.TIP);
        check(helper, HandRules.take(angler.player()), "taken while it swings in");
        helper.runAfterDelay(Catch.REEL_LIFT + Catch.HANG - 2, () -> check(helper, !angler.tackle().isRemoved()
                && count(angler.player(), Items.COD) == 0, "not landed yet"));
        helper.runAfterDelay(Catch.REEL_LIFT + Catch.HANG + 2, () -> {
            check(helper, angler.tackle().isRemoved() && count(angler.player(), Items.COD) == 1, "landed, with no word more from the hand");
            angler.leave(helper);
            helper.succeed();
        });
    }

    /** Everybody's client is told while the catch waits for the hand, and that it does no more. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void waitingIsTold(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        TackleEntity tackle = angler.tackle();
        tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
        tackle.to(TackleState.LIFT);
        check(helper, !tackle.waits(), "nobody said a hand comes");
        helper.runAfterDelay(5, () -> {
            check(helper, !tackle.waits(), "nor yet");
            HandRules.work(angler.player(), 0.0F, 0.0F, true, Anglers.TIP);
        });
        helper.runAfterDelay(8, () -> {
            check(helper, tackle.waits(), "it waits for the hand");
            HandRules.work(angler.player(), 0.0F, 0.0F, false, Anglers.TIP);
        });
        helper.runAfterDelay(11, () -> {
            check(helper, !tackle.isRemoved() && !tackle.waits(), "the hand is gone: it is taken as ever");
            angler.leave(helper);
            helper.succeed();
        });
    }

    // ---- Plain maths ----

    /**
     * The rod raised by 15 degrees and more, to either side, the hand held out for the catch as far as an arm goes: the catch comes
     * within its grasp, at a world scale as well. With the rod level it does straight ahead; the hand at the hip leaves it hanging.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void catchComesToTheHandHeldOut(GameTestHelper helper) {
        for (double scale : new double[] {1.0D, 1.75D}) {
            for (int up = 0; up <= 90; up += 15) {
                for (int aside = -30; aside <= 30; aside += 15) {
                    if (up == 0 && (aside > 0 || scale != 1.0D)) {
                        // Level and turned away from the free hand, the tip is where no arm gets.
                        continue;
                    }
                    Vec3 palm = new Vec3(0.22D, 1.15D, 0.45D);
                    double raised = up * Mth.DEG_TO_RAD;
                    double turned = aside * Mth.DEG_TO_RAD;
                    Vec3 tip = palm.add(Math.sin(turned) * Math.cos(raised) * 1.05D, Math.sin(raised) * 1.05D, Math.cos(turned) * Math.cos(raised) * 1.05D);
                    // Held out from the shoulder at the height the catch hangs, 0.62 m at the most.
                    Vec3 plumb = tip.add(0.0D, -(0.4D + BELOW) / scale, 0.0D);
                    Vec3 shoulder = new Vec3(-0.18D, 1.35D, 0.05D);
                    Vec3 to = plumb.add(0.0D, 0.25D, 0.0D).subtract(shoulder);
                    Vec3 hand = shoulder.add(to.scale(Math.min(1.0D, 0.62D / to.length())));
                    String pose = up + " up, " + aside + " aside, scale " + scale;
                    double share = CatchReach.comes(HEAD.scale(scale), hand.scale(scale), plumb.scale(scale), scale);
                    Vec3 tie = CatchReach.tie(tip.scale(scale), hand.scale(scale), BELOW, scale);
                    Vec3 way = tie.subtract(tip.scale(scale));
                    double lean = Math.toDegrees(Mth.atan2(way.horizontalDistance(), -way.y));
                    check(helper, lean <= CatchReach.LEANS + 0.01D && way.length() >= CatchReach.SHORTEST * scale - 1.0E-6D
                            && way.length() <= CatchReach.LONGEST * scale + 1.0E-6D, pose + ": the line leans " + lean + ", is " + way.length());
                    Vec3 middle = tie.add(way.normalize().scale(BELOW));
                    Vec3 comes = plumb.scale(scale).lerp(middle, share);
                    check(helper, CatchReach.grasps(hand.scale(scale), comes, way.normalize(), 0.5D, 0.3D, scale),
                            pose + ": out of reach by " + comes.distanceTo(hand.scale(scale)) / scale + ", comes " + share);
                }
            }
        }
        for (Vec3 rests : new Vec3[] {new Vec3(-0.25D, 0.85D, 0.05D), new Vec3(-0.45D, 0.9D, 0.25D)}) {
            for (double ahead = 0.4D; ahead <= 1.5D; ahead += 0.1D) {
                check(helper, CatchReach.comes(HEAD, rests, new Vec3(0.22D, 1.0D, ahead), 1.0D) == 0.0D, "a hand at the hip leaves it hanging");
            }
        }
        check(helper, CatchReach.grasps(new Vec3(0.0D, 1.0D, 0.25D), new Vec3(0.0D, 1.0D, 0.0D), new Vec3(0.0D, -1.0D, 0.0D), 0.1D, 0.0D, 1.0D)
                && !CatchReach.grasps(new Vec3(0.0D, 1.0D, 0.35D), new Vec3(0.0D, 1.0D, 0.0D), new Vec3(0.0D, -1.0D, 0.0D), 0.1D, 0.0D, 1.0D)
                && CatchReach.grasps(new Vec3(0.0D, 0.0D, 0.25D), new Vec3(0.0D, 1.0D, 0.0D), new Vec3(0.0D, -1.0D, 0.0D), 2.0D, 0.0D, 1.0D),
                "0.3 m round it, all along a long one");
        helper.succeed();
    }

    // ---- Helpers ----

    /** A cod in the lift, a hand announced for it, and {@code goes} happens to its angler: it is landed once, and {@code after} looks where. */
    private static void gone(GameTestHelper helper, Consumer<ServerPlayer> goes, Consumer<ServerPlayer> after) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        angler.tackle().onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
        angler.tackle().to(TackleState.LIFT);
        HandRules.work(player, 0.0F, 0.0F, true, Anglers.TIP);
        helper.runAfterDelay(5, () -> {
            check(helper, !angler.tackle().isRemoved() && count(player, Items.COD) == 0, "it still swings in");
            goes.accept(player);
        });
        helper.runAfterDelay(10, () -> {
            check(helper, angler.tackle().isRemoved(), "the line is gone");
            check(helper, AnglerProgress.of(player).catches() == 1, "caught once: " + AnglerProgress.of(player).catches());
            after.accept(player);
            items(helper, Items.COD).forEach(ItemEntity::discard);
            if (!player.hasDisconnected()) {
                angler.leave(helper);
            }
            helper.succeed();
        });
    }

    /**
     * {@code kind} lifted and landed, by the hand or ({@code byHand} false) by the hand once and then another by a use; the inventory
     * {@code full} or not. Then {@code after}.
     */
    private static void landed(GameTestHelper helper, Item kind, boolean byHand, boolean full, Consumer<ServerPlayer> after) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        if (full) {
            // In creative a full inventory swallows what comes.
            player.setGameMode(GameType.SURVIVAL);
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                if (player.getInventory().getItem(slot).isEmpty()) {
                    player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
                }
            }
        }
        if (!byHand) {
            ItemStack before = new ItemStack(kind);
            Release.inHand(player, before, null);
            player.getInventory().add(before);
        }
        angler.tackle().onLine().hook(List.of(new ItemStack(kind)), angler.rod());
        angler.tackle().to(TackleState.LIFT);
        HandRules.work(player, 0.0F, 0.0F, true, Anglers.TIP);
        if (byHand) {
            check(helper, HandRules.take(player), "the hand closes on it while it swings in");
        } else {
            helper.runAfterDelay(24, () -> player.getItemInHand(InteractionHand.MAIN_HAND).use(player.level(), player, InteractionHand.MAIN_HAND));
        }
        helper.runAfterDelay(34, () -> {
            check(helper, angler.tackle().isRemoved(), "it was landed");
            after.accept(player);
            items(helper, kind).forEach(ItemEntity::discard);
            angler.leave(helper);
            helper.succeed();
        });
    }

    private static Vec3 water(GameTestHelper helper, Player player) {
        return helper.absoluteVec(new Vec3(5.5D, 1.9D, 2.5D)).subtract(player.getEyePosition());
    }

    private static int count(Player player, Item kind) {
        return player.getInventory().countItem(kind);
    }

    private static AABB around(GameTestHelper helper) {
        return AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(-2, -1, -2)), helper.absolutePos(new BlockPos(12, 5, 12)));
    }

    private static List<ItemEntity> items(GameTestHelper helper, Item kind) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, around(helper), item -> item.getItem().is(kind));
    }

    private static int lying(GameTestHelper helper, Item kind) {
        return items(helper, kind).stream().mapToInt(item -> item.getItem().getCount()).sum();
    }

    private static int cods(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(Cod.class, around(helper)).size();
    }
}
