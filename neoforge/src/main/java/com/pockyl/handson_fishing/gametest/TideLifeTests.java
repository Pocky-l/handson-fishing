package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.life.FishMind;
import com.pockyl.handson_fishing.life.School;

import java.util.ArrayList;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Tide's fish living as ours: its schooling kinds school, its predators hunt (a shark as well, though it is no {@code AbstractFish}),
 * its bottom feeders feed. Registered only with Tide ({@link #register}); {@code runGameTestServerTide} runs these.
 */
@PrefixGameTestTemplate(false)
public final class TideLifeTests {
    private TideLifeTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (Tide.loaded()) {
            event.register(TideLifeTests.class);
        }
    }

    /**
     * Each kind takes its roles: a yellow perch schools, a pike hunts alone, a catfish feeds at the bottom, a bull shark hunts. Four
     * yellow perch spread over the pool form one school close round its leader (Tide's own flocking off).
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 240, batch = LifeTests.BATCH)
    public static void tideFishLiveAsOurs(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        WaterAnimal pike = LifeTests.swimmer(helper, "tide:pike", 5.5D, 5.5D);
        WaterAnimal catfish = LifeTests.swimmer(helper, "tide:catfish", 5.5D, 5.5D);
        WaterAnimal shark = LifeTests.swimmer(helper, "tide:bull_shark", 5.5D, 5.5D);
        check(helper, FishMind.has(pike) && FishMind.of(pike).predator() && !FishMind.of(pike).schools(), "a pike hunts alone");
        check(helper, FishMind.has(catfish) && FishMind.of(catfish).bottomFeeder(), "a catfish feeds at the bottom");
        check(helper, FishMind.has(shark) && FishMind.of(shark).predator(), "a bull shark hunts");
        pike.discard();
        catfish.discard();
        shark.discard();
        List<WaterAnimal> perch = new ArrayList<>();
        perch.add(LifeTests.swimmer(helper, "tide:yellow_perch", 2.5D, 2.5D));
        perch.add(LifeTests.swimmer(helper, "tide:yellow_perch", 8.5D, 2.5D));
        perch.add(LifeTests.swimmer(helper, "tide:yellow_perch", 2.5D, 8.5D));
        perch.add(LifeTests.swimmer(helper, "tide:yellow_perch", 8.5D, 8.5D));
        helper.succeedWhen(() -> {
            School school = FishMind.of(perch.get(0)).school();
            check(helper, school != null && school.size() == 4, "not one school of four yet: " + (school == null ? 0 : school.size()));
            for (WaterAnimal one : perch) {
                check(helper, FishMind.of(one).school() == school, "a perch swims apart");
                check(helper, one.distanceTo(school.leader()) < 3.0D, "a follower is still far: " + one.distanceTo(school.leader()));
            }
            perch.forEach(WaterAnimal::discard);
            LifeTests.leave(helper, player);
        });
    }

    /** A Tide pike dashes into a school of Tide's bluegill: every one darts off. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 300, batch = LifeTests.BATCH)
    public static void tidePikeScattersSchool(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        List<WaterAnimal> bluegill = new ArrayList<>();
        bluegill.add(LifeTests.swimmer(helper, "tide:bluegill", 7.0D, 7.0D));
        bluegill.add(LifeTests.swimmer(helper, "tide:bluegill", 7.8D, 7.2D));
        bluegill.add(LifeTests.swimmer(helper, "tide:bluegill", 7.2D, 7.9D));
        WaterAnimal pike = LifeTests.swimmer(helper, "tide:pike", 2.0D, 2.0D);
        FishMind.of(pike).wantHunt();
        helper.succeedWhen(() -> {
            LifeTests.huntScatters(helper, pike, bluegill);
            bluegill.forEach(WaterAnimal::discard);
            pike.discard();
            LifeTests.leave(helper, player);
        });
    }

    /** A bull shark, one of Tide's big swimmers on their own smooth swimming, dashes into a school of anchovies. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 300, batch = LifeTests.BATCH)
    public static void tideSharkScattersSchool(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        List<WaterAnimal> anchovies = new ArrayList<>();
        anchovies.add(LifeTests.swimmer(helper, "tide:anchovy", 7.0D, 7.0D));
        anchovies.add(LifeTests.swimmer(helper, "tide:anchovy", 7.6D, 7.2D));
        anchovies.add(LifeTests.swimmer(helper, "tide:anchovy", 7.2D, 7.7D));
        WaterAnimal shark = LifeTests.swimmer(helper, "tide:bull_shark", 2.5D, 2.5D);
        FishMind.of(shark).wantHunt();
        helper.succeedWhen(() -> {
            LifeTests.huntScatters(helper, shark, anchovies);
            anchovies.forEach(WaterAnimal::discard);
            shark.discard();
            LifeTests.leave(helper, player);
        });
    }
}
