package com.pockyl.handson_fishing.gametest;

import jdk.jfr.Recording;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.life.Attention;
import com.pockyl.handson_fishing.life.FishMind;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The fish benchmark, run only when the environment variable {@code HANDSON_FISHING_BENCH} gives a number of fish: a lake 96 x 96
 * blocks and 5 deep far from the other tests, a joined player on a pier in its middle looking out, the fish in schools and loners
 * all over it. The server's tick is timed with {@link Attention} off and on in turns, windows of ten seconds after a warm-up; the
 * result goes to the log and to {@code fish-bench.txt} in the server's folder. With {@code HANDSON_FISHING_BENCH_JFR} set, each
 * window is also sampled by Flight Recorder into {@code fish-bench-<n>-<side>.jfr}.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FishBench {
    private static final int SIZE = 96;
    private static final int DEEP = 5;
    /** How far from the tests the lake is, blocks: their fish and players never meet it. */
    private static final int AWAY = 3000;
    private static final int WARM = 400;
    private static final int WINDOW = 200;
    private static final boolean[] SIDES = {false, true, false, true, false, true};
    private static final String[] SCHOOLS = {"perch", "bluegill", "minnow", "carp", "smallmouth_bass", "brown_trout"};
    private static final String[] LONERS = {"catfish", "muskellunge", "gar"};

    private static boolean listening;
    private static int floor;
    private static long tickStart;
    /** The ticks of the window being timed, nanoseconds; null between windows. */
    private static List<Long> timing;

    private FishBench() {
    }

    /** 1.21.11 line: the bench's test, registered by {@link FishingGameTests} only while {@link #fishCount} is above 0. */
    static final GameTest SPEC = new GameTest() {
        @Override
        public String template() {
            return "empty";
        }

        @Override
        public int timeoutTicks() {
            return WARM + WINDOW * SIDES.length + 100;
        }

        @Override
        public String batch() {
            return "fishbench.lake";
        }

        @Override
        public boolean required() {
            return true;
        }

        @Override
        public Class<? extends java.lang.annotation.Annotation> annotationType() {
            return GameTest.class;
        }
    };

    /** The bench's fish from {@code HANDSON_FISHING_BENCH}; 0 when it is not asked for. */
    static int fishCount() {
        String count = System.getenv("HANDSON_FISHING_BENCH");
        return count == null || count.isBlank() ? 0 : Integer.parseInt(count.trim());
    }

    static void run(GameTestHelper helper, int count) {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(FishBench::onTickStart);
            NeoForge.EVENT_BUS.addListener(FishBench::onTickEnd);
            NeoForge.EVENT_BUS.addListener(FishBench::onDeath);
        }
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(BlockPos.ZERO).offset(AWAY, 0, AWAY);
        forced(level, corner, true);
        floor = corner.getY() - 1;
        // Fish of an earlier run, saved with these chunks.
        level.getEntitiesOfClass(AbstractFish.class, new AABB(corner).inflate(SIZE * 1.5D)).forEach(AbstractFish::discard);
        lake(level, corner);
        List<AbstractFish> fish = stock(level, corner, count);
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        double middle = SIZE / 2.0D;
        player.teleportTo(level, corner.getX() + middle, corner.getY() + DEEP + 1.0D, corner.getZ() + middle, java.util.Set.of(), 0.0F, 20.0F, true);

        List<String> lines = new ArrayList<>();
        Map<Boolean, List<Long>> all = Map.of(false, new ArrayList<>(), true, new ArrayList<>());
        boolean jfr = System.getenv("HANDSON_FISHING_BENCH_JFR") != null;
        Recording[] recording = {null};
        int[] tick = {0};
        helper.onEachTick(() -> {
            int now = tick[0]++;
            String only = System.getenv("HANDSON_FISHING_BENCH_ONLY");
            if (only != null) {
                Attention.set(only.equals("on"));
            }
            if (now < WARM) {
                Attention.set(only == null || only.equals("on"));
                return;
            }
            int window = (now - WARM) / WINDOW;
            int inWindow = (now - WARM) % WINDOW;
            if (window >= SIDES.length) {
                return;
            }
            if (inWindow == 0) {
                Attention.set(only != null ? only.equals("on") : SIDES[window]);
                timing = new ArrayList<>();
                if (jfr) {
                    recording[0] = new Recording();
                    recording[0].enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(10));
                    recording[0].start();
                }
            } else if (inWindow == WINDOW - 1) {
                List<Long> times = timing;
                timing = null;
                boolean side = SIDES[window];
                all.get(side).addAll(times);
                lines.add(String.format("window %d %s: mean %.3f ms, median %.3f ms, max %.1f ms, tiers %s, fish %d", window,
                        side ? "on " : "off", mean(times), median(times), times.stream().mapToLong(Long::longValue).max().orElse(0L) / 1.0E6D,
                        tiers(fish), alive(fish)));
                if (recording[0] != null) {
                    try {
                        recording[0].stop();
                        recording[0].dump(Path.of("fish-bench-" + window + "-" + (side ? "on" : "off") + ".jfr"));
                    } catch (IOException e) {
                        lines.add("jfr: " + e);
                    }
                    recording[0].close();
                    recording[0] = null;
                }
                if (window == SIDES.length - 1) {
                    lines.add(0, String.format("fish bench, %d fish: off mean %.3f ms median %.3f ms; on mean %.3f ms median %.3f ms",
                            count, mean(all.get(false)), median(all.get(false)), mean(all.get(true)), median(all.get(true))));
                    fish.stream().filter(one -> !one.isAlive()).forEach(one -> lines.add("lost " + one + ": " + one.getRemovalReason()
                            + (one.getLastDamageSource() != null ? ", " + one.getLastDamageSource().getMsgId() : "")));
                    lines.forEach(HandsOnFishing.LOGGER::info);
                    try {
                        Files.write(Path.of("fish-bench.txt"), lines);
                    } catch (IOException e) {
                        HandsOnFishing.LOGGER.warn("fish bench: {}", e.toString());
                    }
                    Attention.set(true);
                    fish.forEach(AbstractFish::discard);
                    forced(level, corner, false);
                    helper.getLevel().getServer().getPlayerList().remove(player);
                    helper.succeed();
                }
            }
        });
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof AbstractFish fish && Math.abs(fish.getX()) > AWAY / 2.0D) {
            HandsOnFishing.LOGGER.info("fish bench death: {} by {} box {} in water {} tier {} lake floor y {} feet block {} air {}", fish,
                    event.getSource().getMsgId(), fish.getBoundingBox(), fish.isInWater(), FishMind.has(fish) ? Attention.tier(fish) : null,
                    floor, fish.level().getBlockState(fish.blockPosition()), fish.getAirSupply());
        }
    }

    private static void onTickStart(ServerTickEvent.Pre event) {
        tickStart = System.nanoTime();
    }

    private static void onTickEnd(ServerTickEvent.Post event) {
        if (timing != null) {
            timing.add(System.nanoTime() - tickStart);
        }
    }

    /** Keeps the lake's chunks loaded and ticking (or lets them go), so its fish stay the ones counted. */
    private static void forced(ServerLevel level, BlockPos corner, boolean on) {
        for (int x = (corner.getX() - 1) >> 4; x <= (corner.getX() + SIZE) >> 4; x++) {
            for (int z = (corner.getZ() - 1) >> 4; z <= (corner.getZ() + SIZE) >> 4; z++) {
                level.setChunkForced(x, z, on);
            }
        }
    }

    /** Water {@link #DEEP} deep in a glass basin on the ground, a glass pier in the middle up to a block over the water. */
    private static void lake(ServerLevel level, BlockPos corner) {
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        int middle = SIZE / 2;
        for (int x = -1; x <= SIZE; x++) {
            for (int z = -1; z <= SIZE; z++) {
                level.setBlock(corner.offset(x, -1, z), glass, 2);
                boolean rim = x < 0 || z < 0 || x == SIZE || z == SIZE;
                boolean pier = Math.abs(x - middle) <= 1 && Math.abs(z - middle) <= 1;
                for (int y = 0; y <= DEEP; y++) {
                    BlockState state = rim || pier ? (y < DEEP || pier ? glass : Blocks.AIR.defaultBlockState())
                            : y < DEEP ? water : Blocks.AIR.defaultBlockState();
                    level.setBlock(corner.offset(x, y, z), state, 2);
                }
            }
        }
    }

    /** Schools of four to six and a loner now and then, all over the lake, kept from despawning. */
    private static List<AbstractFish> stock(ServerLevel level, BlockPos corner, int count) {
        RandomSource random = RandomSource.create(42L);
        List<AbstractFish> fish = new ArrayList<>();
        while (fish.size() < count) {
            boolean school = random.nextInt(4) != 0;
            String kind = school ? SCHOOLS[random.nextInt(SCHOOLS.length)] : LONERS[random.nextInt(LONERS.length)];
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("aquaculture", kind));
            double x = 3.0D + random.nextDouble() * (SIZE - 6.0D);
            double z = 3.0D + random.nextDouble() * (SIZE - 6.0D);
            if (Math.abs(x - SIZE / 2.0D) < 3.0D && Math.abs(z - SIZE / 2.0D) < 3.0D) {
                continue;
            }
            int many = school ? 4 + random.nextInt(3) : 1;
            for (int i = 0; i < many && fish.size() < count; i++) {
                if (!(type.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED) instanceof AbstractFish one)) {
                    break;
                }
                one.snapTo(corner.getX() + x + random.nextDouble() * 2.0D - 1.0D, corner.getY() + 1.0D + random.nextDouble() * 2.5D,
                        corner.getZ() + z + random.nextDouble() * 2.0D - 1.0D, random.nextFloat() * 360.0F, 0.0F);
                one.setPersistenceRequired();
                level.addFreshEntity(one);
                fish.add(one);
            }
        }
        return fish;
    }

    private static String tiers(List<AbstractFish> fish) {
        Map<Attention.Tier, Integer> tiers = new EnumMap<>(Attention.Tier.class);
        for (AbstractFish one : fish) {
            if (one.isAlive() && FishMind.has(one)) {
                tiers.merge(Attention.tier(one), 1, Integer::sum);
            }
        }
        return tiers.toString();
    }

    private static long alive(List<AbstractFish> fish) {
        return fish.stream().filter(AbstractFish::isAlive).count();
    }

    private static double mean(List<Long> times) {
        return times.stream().mapToLong(Long::longValue).average().orElse(0.0D) / 1.0E6D;
    }

    private static double median(List<Long> times) {
        long[] sorted = times.stream().mapToLong(Long::longValue).sorted().toArray();
        return sorted.length == 0 ? 0.0D : sorted[sorted.length / 2] / 1.0E6D;
    }
}
