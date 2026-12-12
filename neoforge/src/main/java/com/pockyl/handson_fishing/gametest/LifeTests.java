package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.life.Attention;
import com.pockyl.handson_fishing.life.Calm;
import com.pockyl.handson_fishing.life.Feed;
import com.pockyl.handson_fishing.life.FishMind;
import com.pockyl.handson_fishing.life.LakeFish;
import com.pockyl.handson_fishing.life.School;
import com.pockyl.handson_fishing.life.SwimControl;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.ArrayList;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/** Fish living in the water: schools hold together, a fish gulps air and leaps, a predator bursts a school, all only near players. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LifeTests {
    /**
     * Their own batch: the players they join would make the fish of other tests despawn (a water animal goes at once with the
     * nearest player over 64 blocks away).
     */
    static final String BATCH = "fish_life";

    private LifeTests() {
    }

    /** Four perch spread over the pool form one school, every follower close round its leader. */
    @GameTest(template = "pool", timeoutTicks = 240, batch = BATCH)
    public static void schoolStaysTogether(GameTestHelper helper) {
        deepPool(helper);
        // Fish far from every player hardly think (Attention): a watcher keeps them awake.
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        List<AbstractFish> perch = new ArrayList<>();
        perch.add(fish(helper, "perch", 2.5D, 2.5D));
        perch.add(fish(helper, "perch", 8.5D, 2.5D));
        perch.add(fish(helper, "perch", 2.5D, 8.5D));
        perch.add(fish(helper, "perch", 8.5D, 8.5D));
        helper.succeedWhen(() -> {
            School school = FishMind.of(perch.get(0)).school();
            check(helper, school != null && school.size() == 4, "not one school of four yet: " + (school == null ? 0 : school.size()));
            for (AbstractFish one : perch) {
                check(helper, FishMind.of(one).school() == school, "a perch swims apart");
                check(helper, one.distanceTo(school.leader()) < 3.0D, "a follower is still far: " + one.distanceTo(school.leader()));
            }
            leave(helper, player);
        });
    }

    /** Fish removed from a school forget it and the rest keep swimming without a crash, down to a lone one (GitHub #2). */
    @GameTest(template = "pool", timeoutTicks = 300, batch = BATCH)
    public static void brokenUpSchoolLetsGo(GameTestHelper helper) {
        deepPool(helper);
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        List<AbstractFish> perch = new ArrayList<>();
        perch.add(fish(helper, "perch", 2.5D, 2.5D));
        perch.add(fish(helper, "perch", 8.5D, 2.5D));
        perch.add(fish(helper, "perch", 5.5D, 8.5D));
        AbstractFish[] gone = new AbstractFish[2];
        int[] step = {0};
        helper.succeedWhen(() -> {
            School school = FishMind.of(perch.get(0)).school();
            if (step[0] == 0) {
                check(helper, school != null && school.size() == 3, "not one school of three yet");
                gone[0] = school.leader();
                gone[0].discard();
                step[0] = 1;
            }
            if (step[0] == 1) {
                // The followers look again: the removed leader is let go and the other two go on as a school.
                check(helper, FishMind.of(gone[0]).school() == null, "the removed leader still points at its school");
                List<AbstractFish> left = new ArrayList<>(perch);
                left.remove(gone[0]);
                School rest = FishMind.of(left.get(0)).school();
                check(helper, rest != null && rest.size() == 2 && !rest.has(gone[0]), "the rest are not a school of two");
                gone[1] = rest.leader();
                gone[1].discard();
                step[0] = 2;
            }
            // A school of one is no school: nobody points at it.
            for (AbstractFish one : perch) {
                check(helper, FishMind.of(one).school() == null, "a fish still points at a broken-up school");
            }
            leave(helper, player);
        });
    }

    /** A perch at the bottom rises until its back is at the surface and gulps there. */
    @GameTest(template = "pool", timeoutTicks = 200, batch = BATCH)
    public static void fishSurfacesAndGulps(GameTestHelper helper) {
        deepPool(helper);
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        AbstractFish perch = fish(helper, "perch", 5.5D, 5.5D);
        FishMind.of(perch).wantGulp();
        double surface = helper.absoluteVec(new Vec3(0.0D, 1.85D, 0.0D)).y;
        double[] top = {Double.NEGATIVE_INFINITY};
        helper.succeedWhen(() -> {
            top[0] = Math.max(top[0], perch.getBoundingBox().maxY);
            check(helper, FishMind.of(perch).lastGulp() > 0L, "no gulp yet");
            check(helper, top[0] > surface - 0.25D, "gulped without reaching the surface: its back at " + top[0]);
            leave(helper, player);
        });
    }

    /** A gulp takes its time: the perch hangs with its back at the surface for seconds, then goes down again. */
    @GameTest(template = "pool", timeoutTicks = 420, batch = BATCH)
    public static void gulpTakesItsTime(GameTestHelper helper) {
        deepPool(helper);
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        AbstractFish perch = fish(helper, "perch", 5.5D, 5.5D);
        FishMind.of(perch).wantGulp();
        double surface = helper.absoluteVec(new Vec3(0.0D, 1.85D, 0.0D)).y;
        int[] up = {0};
        helper.succeedWhen(() -> {
            boolean atTop = perch.getBoundingBox().maxY > surface - 0.3D;
            if (FishMind.of(perch).lastGulp() > 0L && atTop) {
                up[0]++;
            }
            check(helper, up[0] > 0 && !atTop, "not up and down again yet");
            check(helper, up[0] >= 60, "it stayed at the surface only " + up[0] + " ticks");
            leave(helper, player);
        });
    }

    /** Bread thrown into the water: a perch comes up under it, nips at it until it is gone, and the water there counts as fed. */
    @GameTest(template = "pool", timeoutTicks = 600, batch = BATCH)
    public static void fishEatThrownBread(GameTestHelper helper) {
        deepPool(helper);
        Feed.clear();
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        AbstractFish perch = fish(helper, "perch", 2.5D, 2.5D);
        Vec3 at = helper.absoluteVec(new Vec3(7.5D, 1.9D, 7.5D));
        ItemEntity bread = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, new ItemStack(Items.BREAD));
        bread.setDeltaMovement(Vec3.ZERO);
        bread.setNeverPickUp();
        helper.getLevel().addFreshEntity(bread);
        helper.succeedWhen(() -> {
            check(helper, perch.getMoveControl() instanceof SwimControl, "the perch swims as vanilla's fish");
            check(helper, bread.isRemoved(), "the bread is still there");
            check(helper, FishMind.of(perch).lastFed() > 0L, "eaten, but not by the perch");
            check(helper, Feed.fed(helper.getLevel(), at), "the water there is not fed");
            Feed.clear();
            leave(helper, player);
        });
    }

    /** Fish shy away from a player moving about on the bank, not from one standing still or sneaking. */
    @GameTest(template = "pool", timeoutTicks = 60, batch = BATCH)
    public static void stillAnglerDoesNotScareFish(GameTestHelper helper) {
        deepPool(helper);
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -3.0D));
        int[] ticks = {0};
        helper.onEachTick(() -> {
            ticks[0]++;
            if (ticks[0] == 10) {
                check(helper, !Calm.scares(player), "a player standing still scares the fish");
            } else if (ticks[0] > 10 && ticks[0] < 20) {
                // Walks along the bank.
                player.teleportTo(helper.getLevel(), player.getX() + 0.2D, player.getY(), player.getZ(), java.util.Set.of(), 0.0F, 0.0F, true);
            } else if (ticks[0] == 21) {
                check(helper, Calm.scares(player), "a player walking about does not scare the fish");
                player.setShiftKeyDown(true);
                player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
            } else if (ticks[0] == 22) {
                check(helper, !Calm.scares(player), "a sneaking player scares the fish");
                leave(helper, player);
                helper.succeed();
            }
        });
    }

    /** A perch leaps out in an arc and falls back into the pool, alive and in the water. */
    @GameTest(template = "pool", timeoutTicks = 200, batch = BATCH)
    public static void fishLeapsBackIntoWater(GameTestHelper helper) {
        deepPool(helper);
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        AbstractFish perch = fish(helper, "perch", 5.5D, 5.5D);
        FishMind.of(perch).wantLeap();
        double surface = helper.absoluteVec(new Vec3(0.0D, 1.85D, 0.0D)).y;
        boolean[] out = {false};
        helper.succeedWhen(() -> {
            out[0] |= perch.getY() > surface;
            check(helper, out[0] && FishMind.of(perch).lastLeap() > 0L, "it has not leapt out yet");
            check(helper, perch.isAlive() && perch.isInWater() && perch.getY() < surface, "it is still in the air");
            Vec3 at = helper.relativeVec(perch.position());
            check(helper, at.x > 1.0D && at.x < 10.0D && at.z > 1.0D && at.z < 10.0D, "it fell outside the pool: " + at);
            leave(helper, player);
        });
    }

    /**
     * With nobody near a fish asked to gulp does not; a player 40 blocks off looking away changes nothing; once they turn to it, it
     * gulps: a sign seen from afar. Its own batch: no other test's players nearby.
     */
    @GameTest(template = "pool", timeoutTicks = 260, batch = "fish_life_range")
    public static void nothingRunsBeyondRange(GameTestHelper helper) {
        Anglers.open(helper);
        deepPool(helper);
        AbstractFish perch = fish(helper, "perch", 5.5D, 5.5D);
        FishMind.of(perch).wantGulp();
        ServerPlayer[] player = {null};
        int[] ticks = {0};
        helper.onEachTick(() -> {
            ticks[0]++;
            if (ticks[0] == 60) {
                check(helper, FishMind.of(perch).lastGulp() == 0L, "gulped with nobody near");
                player[0] = watcher(helper, new Vec3(5.5D, 2.0D, -35.0D));
                look(player[0], 180.0F);
            } else if (ticks[0] == 120) {
                check(helper, FishMind.of(perch).lastGulp() == 0L, "gulped behind the back of the player 40 blocks off");
                look(player[0], 0.0F);
            } else if (ticks[0] > 120 && FishMind.of(perch).lastGulp() > 0L) {
                leave(helper, player[0]);
                helper.succeed();
            }
        });
    }

    /** A quiet pool three blocks deep under the sky gets a school or a loner of a kind its fishing gives. Alone: no fish round it. */
    @GameTest(template = "pool", timeoutTicks = 40, batch = "fish_life_lake")
    public static void quietLakeGetsFish(GameTestHelper helper) {
        deepPool(helper);
        for (int x = 0; x <= 10; x++) {
            for (int z = 0; z <= 10; z++) {
                helper.setBlock(x, -2, z, Blocks.STONE);
                if (x >= 1 && x <= 9 && z >= 1 && z <= 9) {
                    helper.setBlock(x, -1, z, Blocks.WATER);
                }
            }
        }
        BlockPos top = helper.absolutePos(new BlockPos(5, 1, 5));
        check(helper, LakeFish.fill(helper.getLevel(), top), "the quiet pool got no fish");
        AABB pool = AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(0, -2, 0)), helper.absolutePos(new BlockPos(11, 3, 11)));
        List<AbstractFish> fish = helper.getLevel().getEntitiesOfClass(AbstractFish.class, pool);
        check(helper, !fish.isEmpty() && fish.stream().allMatch(FishMind::lively), "no living fish in the pool: " + fish);
        // By the block: a fish's own in-water flag is set at its first tick.
        check(helper, fish.stream().allMatch(one -> helper.getLevel().getFluidState(BlockPos.containing(one.getBoundingBox().getCenter()))
                .is(FluidTags.WATER)), "a fish was put out of the water");
        fish.forEach(AbstractFish::discard);
        helper.succeed();
    }

    /** The pool two blocks deep, open to the sky. */
    static void deepPool(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
    }

    static AbstractFish fish(GameTestHelper helper, String kind, double x, double z) {
        AbstractFish fish = (AbstractFish) LiveFish.typeOf(Anglers.kind(kind, Items.COD)).orElseThrow().create(helper.getLevel(), net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        Vec3 at = helper.absoluteVec(new Vec3(x, 0.3D, z));
        fish.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        fish.setPersistenceRequired();
        helper.getLevel().addFreshEntity(fish);
        return fish;
    }

    /** Any mod's swimmer by its entity id at {@code (x, z)} (relative) in the pool, kept from despawning. */
    @SuppressWarnings("removal")
    static WaterAnimal swimmer(GameTestHelper helper, String id, double x, double z) {
        WaterAnimal fish = (WaterAnimal) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id)).create(helper.getLevel(), net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        Vec3 at = helper.absoluteVec(new Vec3(x, 0.3D, z));
        fish.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        fish.setPersistenceRequired();
        helper.getLevel().addFreshEntity(fish);
        return fish;
    }

    /** {@code hunter} dashed into the school of {@code prey}: every one of them darted off or leapt. */
    static void huntScatters(GameTestHelper helper, WaterAnimal hunter, List<? extends WaterAnimal> prey) {
        long hunt = FishMind.of(hunter).lastHunt();
        check(helper, hunt > 0L, "no dash yet");
        for (WaterAnimal one : prey) {
            FishMind mind = FishMind.of(one);
            check(helper, mind.lastStartle() >= hunt || mind.lastLeap() >= hunt, "a fish of the school did not dart off");
        }
    }

    /**
     * A fish thinks as much as a player may see of it: seen at 35 blocks in sight, far behind their back (only after two looks),
     * near again at once when they come within 16 blocks. Its own batch: no other test's players nearby.
     */
    @GameTest(template = "pool", timeoutTicks = 200, batch = "fish_attention")
    public static void fishThinksAsItIsSeen(GameTestHelper helper) {
        deepPool(helper);
        AbstractFish perch = fish(helper, "perch", 5.5D, 5.5D);
        ServerPlayer player = watcher(helper, new Vec3(5.5D, 2.0D, -30.0D));
        look(player, 0.0F);
        int[] ticks = {0};
        helper.onEachTick(() -> {
            ticks[0]++;
            if (ticks[0] == 40) {
                check(helper, Attention.tier(perch) == Attention.Tier.SEEN, "not seen in sight 35 blocks off: " + Attention.tier(perch));
                look(player, 180.0F);
            } else if (ticks[0] == 45) {
                check(helper, Attention.tier(perch) == Attention.Tier.SEEN, "dropped a tier at the first look");
            } else if (ticks[0] == 80) {
                check(helper, Attention.tier(perch) == Attention.Tier.FAR, "not far behind the back: " + Attention.tier(perch));
                Vec3 near = helper.absoluteVec(new Vec3(5.5D, 2.0D, -6.0D));
                player.teleportTo(helper.getLevel(), near.x, near.y, near.z, java.util.Set.of(), 180.0F, 0.0F, true);
            } else if (ticks[0] == 92) {
                check(helper, Attention.tier(perch) == Attention.Tier.NEAR, "not near at once 12 blocks off: " + Attention.tier(perch));
                leave(helper, player);
                helper.succeed();
            }
        });
    }

    /** Turns a player to {@code yaw}, looking level (0: toward the pool from its north side). */
    private static void look(ServerPlayer player, float yaw) {
        player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), yaw, 0.0F, true);
    }

    /** A joined player at {@code at} (relative), near enough for the fish to live but off the pool, not frightening them. */
    static ServerPlayer watcher(GameTestHelper helper, Vec3 at) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        Vec3 there = helper.absoluteVec(at);
        player.teleportTo(helper.getLevel(), there.x, there.y, there.z, java.util.Set.of(), 0.0F, 0.0F, true);
        return player;
    }

    static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().getServer().getPlayerList().remove(player);
    }
}
