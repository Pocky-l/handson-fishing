package com.pockyl.handson_fishing.gametest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.pockyl.handson_fishing.HandsOnFishing;

/**
 * 1.21.11 line: the game tests as registry entries. Every static method marked {@link GameTest} in the classes below is a test
 * function and a test instance named as on the other lines (the method's name in lower case), on {@code handson_fishing:<template>};
 * each batch is an environment of its own, so its tests run apart from the others. With sky access: no barrier roof over the
 * structure, which a cast would hit (the other lines' tests have none either).
 */
public final class FishingGameTests {
    private static final List<Class<?>> CLASSES = List.of(BaitTests.class, BenchTests.class, ByHandTests.class, CastTests.class, CatchChanceTests.class,
            ExperienceTests.class, FightTests.class, GestureTests.class, GripTests.class, HandLineTests.class, HandRulesTests.class,
            JournalHandTests.class, JournalTests.class, LandingTests.class, LavaTests.class, LifeTests.class, LiveFishTests.class, ModGameTests.class,
            NewsTests.class, OtherFishTests.class, SizeTests.class, SpoonTests.class, StartTests.class);
    /** The tests that need Aquaculture, registered only when it is installed ({@code runGameTestServerAqua}). */
    private static final List<Class<?>> AQUACULTURE = List.of(AquacultureTests.class, FilletTests.class);
    /** The tests that need Starcatcher, registered only when it is installed ({@code runGameTestServerStarcatcher}). */
    private static final List<Class<?>> STARCATCHER = List.of(StarcatcherTests.class, StarcatcherCatchTests.class,
            StarcatcherLifeTests.class);
    /** The tests that need Lava Fishing, registered only when it is installed ({@code runGameTestServerLava}). */
    private static final List<Class<?>> LAVA_FISHING = List.of(LavaFishingTests.class);
    /** Blocks kept clear round each test's structure: a cast flies far, and must not come down in another test. */
    private static final int PADDING = 12;
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION,
            HandsOnFishing.MOD_ID);

    private record Test(String name, GameTest spec, Consumer<GameTestHelper> function) {
    }

    private static final List<Test> TESTS = new ArrayList<>();

    private FishingGameTests() {
    }

    /** Registers the tests when the game test framework is on (the game test server and dev runs that enable it). */
    public static void register(IEventBus modBus) {
        if (!GameTestHooks.isGametestEnabled()) {
            return;
        }
        List<Class<?>> holders = new ArrayList<>(CLASSES);
        if (com.pockyl.handson_fishing.compat.StardewFishing.loaded()) {
            holders.add(StardewFishingTests.class);
        }
        if (net.neoforged.fml.ModList.get().isLoaded("artifacts")) {
            holders.add(ArtifactsTests.class);
        }
        if (com.pockyl.handson_fishing.compat.QualityFood.loaded() && com.pockyl.handson_fishing.compat.ProjectMmo.loaded()) {
            holders.add(AnglerModsTests.class);
        }
        if (com.pockyl.handson_fishing.compat.Aquaculture.loaded()) {
            holders.addAll(AQUACULTURE);
        }
        if (com.pockyl.handson_fishing.compat.Starcatcher.loaded()) {
            holders.addAll(STARCATCHER);
        }
        if (com.pockyl.handson_fishing.compat.LavaFishing.loaded()) {
            holders.addAll(LAVA_FISHING);
        }
        for (Class<?> holder : holders) {
            for (Method method : holder.getDeclaredMethods()) {
                GameTest spec = method.getAnnotation(GameTest.class);
                if (spec != null && Modifier.isStatic(method.getModifiers())) {
                    TESTS.add(new Test(method.getName().toLowerCase(Locale.ROOT), spec, helper -> invoke(method, helper)));
                }
            }
        }
        int bench = FishBench.fishCount();
        if (bench > 0) {
            TESTS.add(new Test("fish_bench", FishBench.SPEC, helper -> FishBench.run(helper, bench)));
        }
        for (Test test : TESTS) {
            FUNCTIONS.register(test.name(), test::function);
        }
        FUNCTIONS.register(modBus);
        modBus.addListener(FishingGameTests::registerTests);
    }

    private static void invoke(Method method, GameTestHelper helper) {
        try {
            method.setAccessible(true);
            method.invoke(null, helper);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void registerTests(RegisterGameTestsEvent event) {
        Map<String, Holder<TestEnvironmentDefinition<?>>> batches = new HashMap<>();
        for (Test test : TESTS) {
            Holder<TestEnvironmentDefinition<?>> environment = batches.computeIfAbsent(test.spec().batch(),
                    batch -> event.registerEnvironment(HandsOnFishing.id("batch_" + batch),
                            new TestEnvironmentDefinition.AllOf(List.of())));
            Identifier id = HandsOnFishing.id(test.name());
            TestData<Holder<TestEnvironmentDefinition<?>>> data = new TestData<>(environment, HandsOnFishing.id(test.spec().template()),
                    test.spec().timeoutTicks(), 0, test.spec().required(), Rotation.NONE, false, 1, 1, true, PADDING);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
    }
}
