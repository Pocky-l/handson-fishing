package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.life.FishMind;
import com.pockyl.handson_fishing.life.School;
import com.pockyl.handson_fishing.tackle.LiveFish;

import java.util.ArrayList;
import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Starcatcher's fish living as ours: its one stand-in entity takes the roles of the kind it wears, so its minnows school apart from
 * its pike and the pike hunts them; one poured from a bucket comes to life once it is dressed. Registered only with Starcatcher
 * ({@link #register}); {@code runGameTestServerStarcatcher} runs these.
 */
@PrefixGameTestTemplate(false)
public final class StarcatcherLifeTests {
    private StarcatcherLifeTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (Starcatcher.loaded()) {
            event.register(StarcatcherLifeTests.class);
        }
    }

    /** Three minnows school together; a pike, the same entity dressed otherwise, keeps out of their school and hunts. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 240, batch = LifeTests.BATCH)
    public static void standInsSchoolByKind(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        Item minnow = Anglers.item(Starcatcher.MOD_ID, "crystalback_minnow");
        List<AbstractFish> minnows = new ArrayList<>();
        minnows.add(standIn(helper, minnow, 2.5D, 2.5D));
        minnows.add(standIn(helper, minnow, 8.5D, 2.5D));
        minnows.add(standIn(helper, minnow, 2.5D, 8.5D));
        AbstractFish pike = standIn(helper, Anglers.item(Starcatcher.MOD_ID, "aquamarine_pike"), 8.5D, 8.5D);
        FishMind pikeMind = FishMind.of(pike);
        check(helper, pikeMind.predator() && !pikeMind.schools() && pikeMind.kind() != FishMind.of(minnows.get(0)).kind(),
                "the pike is a hunting loner of its own kind");
        helper.succeedWhen(() -> {
            School school = FishMind.of(minnows.get(0)).school();
            check(helper, school != null && school.size() == 3, "not one school of three yet: " + (school == null ? 0 : school.size()));
            for (AbstractFish one : minnows) {
                check(helper, FishMind.of(one).school() == school, "a minnow swims apart");
            }
            check(helper, !school.has(pike) && pikeMind.school() == null, "the pike joined the minnows");
            // Starcatcher's fish never despawn: gone with the test, or they fill the next batches' pools.
            minnows.forEach(AbstractFish::discard);
            pike.discard();
            LifeTests.leave(helper, player);
        });
    }

    /** A pike stand-in dashes into a school of minnow stand-ins (smaller by their kinds' weights): every one darts off. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 300, batch = LifeTests.BATCH)
    public static void standInPikeScattersMinnows(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        Item minnow = Anglers.item(Starcatcher.MOD_ID, "crystalback_minnow");
        List<AbstractFish> minnows = new ArrayList<>();
        minnows.add(standIn(helper, minnow, 7.0D, 7.0D));
        minnows.add(standIn(helper, minnow, 7.8D, 7.2D));
        minnows.add(standIn(helper, minnow, 7.2D, 7.9D));
        AbstractFish pike = standIn(helper, Anglers.item(Starcatcher.MOD_ID, "aquamarine_pike"), 2.0D, 2.0D);
        FishMind.of(pike).wantHunt();
        helper.succeedWhen(() -> {
            LifeTests.huntScatters(helper, pike, minnows);
            minnows.forEach(AbstractFish::discard);
            pike.discard();
            LifeTests.leave(helper, player);
        });
    }

    /** Poured from Starcatcher's bucket a stand-in is dressed only after it joins: it comes to life as its kind at the tick's end. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 20, batch = LifeTests.BATCH)
    public static void pouredStandInComesToLife(GameTestHelper helper) {
        LifeTests.deepPool(helper);
        ServerPlayer player = LifeTests.watcher(helper, new Vec3(5.5D, 2.0D, -10.0D));
        Item minnow = Anglers.item(Starcatcher.MOD_ID, "crystalback_minnow");
        AbstractFish fish = (AbstractFish) LiveFish.typeOf(minnow).orElseThrow().create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(5.5D, 0.3D, 5.5D));
        fish.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(fish);
        check(helper, !FishMind.has(fish), "an undressed stand-in got a life of no kind");
        Starcatcher.dress(fish, minnow);
        helper.succeedWhen(() -> {
            check(helper, FishMind.has(fish) && FishMind.of(fish).kind() == minnow && FishMind.of(fish).schools(),
                    "the poured minnow has no life of its kind yet");
            fish.discard();
            LifeTests.leave(helper, player);
        });
    }

    private static AbstractFish standIn(GameTestHelper helper, Item kind, double x, double z) {
        AbstractFish fish = (AbstractFish) LiveFish.typeOf(kind).orElseThrow().create(helper.getLevel());
        Starcatcher.dress(fish, kind);
        Vec3 at = helper.absoluteVec(new Vec3(x, 0.3D, z));
        fish.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        fish.setPersistenceRequired();
        helper.getLevel().addFreshEntity(fish);
        return fish;
    }
}
