package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.FishFight;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;

/**
 * The bite and the fish as the server decides them: nibbles before the take, the strike window, a pull hooking the fish while it
 * nibbles as while it takes, a hooked fish never lost (no snap, no slack throw), the drag slipping at the top of a pull until use
 * is let go, a bigger fish straining the line sooner, and a fish played to the end shown on the line and landed with
 * the catch rolled from the fishing loot.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FightTests {
    private FightTests() {
    }

    /** One to four nibbles, then the take; the take lasts the hook's window and, left alone, the fish goes and the float stays. */
    @GameTest(template = "pool", timeoutTicks = 320)
    public static void nibblesThenTake(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, false, false);
        TackleEntity bobber = angler.tackle();
        int[] tick = {0};
        int[] takeAt = {-1};
        int[] goneAt = {-1};
        int[] nibbles = {0};
        int[] window = {0};
        helper.runAfterDelay(5, () -> {
            bobber.onLine().arrive();
            nibbles[0] = bobber.nibblesLeft();
        });
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] <= 5) {
                return;
            }
            if (takeAt[0] < 0 && bobber.state() == TackleState.TAKE) {
                takeAt[0] = tick[0];
                window[0] = bobber.takeTicksLeft();
            } else if (takeAt[0] >= 0 && goneAt[0] < 0 && bobber.state() == TackleState.WAIT) {
                goneAt[0] = tick[0];
            }
        });
        helper.runAfterDelay(250, () -> {
            check(helper, nibbles[0] >= 1 && nibbles[0] <= Catch.MAX_NIBBLES, "one to four nibbles: " + nibbles[0]);
            check(helper, takeAt[0] > 5 && takeAt[0] - 5 <= 100, "the take comes after the nibbles, within five seconds: " + takeAt[0]);
            check(helper, window[0] >= Catch.TAKE_MIN - 2 && window[0] <= Catch.TAKE_MIN,
                    "a plain hook's take lasts three seconds: " + window[0]);
            int lasted = goneAt[0] - takeAt[0];
            check(helper, goneAt[0] > 0 && Math.abs(lasted - window[0]) <= 2, "the take lasts its window: " + lasted + " of " + window[0]);
            check(helper, !bobber.isRemoved() && bobber.caught().isEmpty(), "a missed take leaves the float on the water, empty");
            angler.leave(helper);
            helper.succeed();
        });
    }

    /** A click during the nibbles hooks the fish, as one during the take does: a fish at the bait is never missed by a pull. */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void strikeWindow(GameTestHelper helper) {
        Anglers.Out early = Anglers.out(helper, RodMaterial.WOODEN, false, false);
        Anglers.Out struck = Anglers.out(helper, RodMaterial.WOODEN, false, false);
        boolean[] hooked = {false};
        int[] tick = {0};
        // Every step from one tick task: the framework's tasks must not be added while it runs them.
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 5) {
                early.tackle().onLine().arrive();
                struck.tackle().onLine().arrive();
            } else if (tick[0] == 6) {
                check(helper, early.tackle().state() == TackleState.NIBBLE, "the fish tries the bait: " + early.tackle().state());
                early.use();
                check(helper, early.tackle().state() == TackleState.FIGHT && !early.tackle().isRemoved()
                        && !early.tackle().caught().isEmpty(), "a pull during the nibbles hooks the fish: " + early.tackle().state());
            } else if (tick[0] > 6 && !hooked[0] && struck.tackle().state() == TackleState.TAKE) {
                struck.use();
                hooked[0] = true;
                check(helper, struck.tackle().state() == TackleState.FIGHT && !struck.tackle().isRemoved()
                        && !struck.tackle().caught().isEmpty(), "a strike during the take hooks the fish: " + struck.tackle().state());
                early.leave(helper);
                struck.leave(helper);
                helper.succeed();
            }
        });
    }

    /**
     * Reeled without a pause, a cod on a wooden rod pulls the line to its top and the drag slips: the fish comes no closer, and
     * it is not lost. Let go, the line eases (once a run is over) and the reel bites again. Nothing is taken from the rod.
     */
    @GameTest(template = "pool", timeoutTicks = 400)
    public static void dragSlips(GameTestHelper helper) {
        // A reel: a pole lifts any tired fish out at once, which would end the test early.
        // The hook goes on before the cast: the rod's parts cannot change while its line is out.
        Anglers.Out bare = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        bare.tackle().discard();
        ItemStack ironHook = new ItemStack(FishingItems.IRON_HOOK.get());
        RodTackle.slots(bare.rod()).setStackInSlot(RodSlots.HOOK, ironHook);
        Anglers.Out angler = new Anglers.Out(bare.player(), TackleEntity.placed(bare.player(), bare.rod(),
                helper.absoluteVec(new Vec3(5.5D, 1.85D, 5.5D)), TackleState.WAIT));
        int[] tick = {0};
        int[] slipAt = {-1};
        int[] gripAt = {-1};
        int[] calmFrom = {-1};
        double[] slipDistance = {0.0D};
        double[] holdAt = {0.0D};
        helper.onEachTick(() -> {
            tick[0]++;
            TackleEntity bobber = angler.tackle();
            if (tick[0] == 5) {
                // A cod weighs 12 lb at the least: power 3 or more against a wooden rod's 2.
                bobber.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
                // One long run, so the fish does not tire and surface while the test pulls.
                bobber.onLine().fight().runNow(helper.getLevel().getRandom());
                return;
            }
            if (tick[0] < 5) {
                return;
            }
            check(helper, !bobber.isRemoved() && bobber.state().fighting(), "the fish is never lost: " + bobber.state());
            FishFight fight = bobber.onLine().fight();
            if (slipAt[0] < 0) {
                angler.reel();
                if (fight.slipping()) {
                    slipAt[0] = tick[0];
                    slipDistance[0] = distance(angler);
                }
            } else if (tick[0] < slipAt[0] + 15) {
                // Still cranking against the slipping drag (not long enough to tear the hook out): the fish gains line.
                angler.reel();
                check(helper, fight.slipping(), "the drag keeps slipping while use is held");
            } else if (gripAt[0] < 0) {
                if (tick[0] == slipAt[0] + 40) {
                    // The run goes on, let go (the held use has stopped turning the reel by now): the line out holds it.
                    holdAt[0] = distance(angler);
                }
                if (tick[0] == slipAt[0] + 60) {
                    check(helper, distance(angler) <= holdAt[0] + 0.1D,
                            "let go, the line out holds the running fish: " + distance(angler) + " from " + holdAt[0]);
                }
                if (tick[0] == slipAt[0] + 15) {
                    check(helper, distance(angler) >= slipDistance[0] - 0.05D,
                            "no line came in while the drag slipped: " + distance(angler) + " from " + slipDistance[0]);
                }
                if (fight.running() || calmFrom[0] < 0) {
                    // A running fish keeps the line taut: it eases once the run is over.
                    calmFrom[0] = tick[0];
                }
                if (tick[0] == slipAt[0] + 40) {
                    // A held use keeps the reel turning a few ticks after the last repeat.
                    check(helper, !fight.slipping(), "let go, the drag gives no more line");
                }
                if (!fight.locked()) {
                    gripAt[0] = tick[0];
                }
            } else {
                check(helper, slipAt[0] - 5 <= 60, "a running cod pulls the line to its top within three seconds: " + (slipAt[0] - 5));
                check(helper, gripAt[0] - calmFrom[0] <= 20, "let go, the line eases within a second of the run: " + (gripAt[0] - calmFrom[0]));
                check(helper, !RodTackle.hook(angler.rod()).isNone(), "the hook stays on the rod");
                check(helper, bobber.state().fighting(), "a short slip does not lose the fish: " + bobber.state());
                angler.leave(helper);
                helper.succeed();
            }
        });
    }

    /** The bigger the fish, the sooner a pull brings the line to its top; a stronger rod and reel hold it longer. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void biggerFishStrains(GameTestHelper helper) {
        RandomSource random = helper.getLevel().getRandom();
        int small = pullTicks(new FishFight(1, 2, 1.0F, false, random), random);
        int cod = pullTicks(new FishFight(3, 2, 1.0F, false, random), random);
        int tuna = pullTicks(new FishFight(5, 2, 1.0F, false, random), random);
        int strong = pullTicks(new FishFight(5, 5, 1.6F, false, random), random);
        check(helper, small > cod && cod > tuna, "bigger fish strain sooner: " + small + ", " + cod + ", " + tuna);
        check(helper, strong > tuna * 2, "a neptunium rod and reel hold a tuna far longer: " + strong + " against " + tuna);
        check(helper, pullTicks(new FishFight(0, 2, 1.0F, false, random), random) < 0, "dead weight never strains the line");
        helper.succeed();
    }

    /**
     * Even a small fish fights, never reeled straight in: it bolts at the strike, shakes its head, locks
     * the line at least once, and tires only once it has been pumped a while; a stronger rod tires it sooner.
     */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void smallFishFights(GameTestHelper helper) {
        RandomSource random = RandomSource.create(11L);
        FishFight fight = new FishFight(1, 2, 1.0F, false, random);
        check(helper, fight.running() && !fight.tired(), "a small fish bolts at the strike");
        int shakes = 0;
        int locks = 0;
        int reeled = 0;
        boolean wasLocked = false;
        for (int i = 0; i < 2000 && !fight.tired(); i++) {
            boolean reel = !fight.locked();
            fight.tick(reel, random);
            reeled += reel ? 1 : 0;
            shakes += fight.shookNow() ? 1 : 0;
            locks += fight.locked() && !wasLocked ? 1 : 0;
            wasLocked = fight.locked();
        }
        check(helper, fight.tired(), "pumped long enough, it tires");
        check(helper, fight.escape() == null, "pumping never loses it: " + fight.escape());
        check(helper, shakes >= 1 && locks >= 1, "it shook its head and locked the line: " + shakes + " shakes, " + locks + " locks");
        check(helper, reeled >= 60, "it took a while to tire: " + reeled + " ticks of reeling");
        check(helper, tireTicks(new FishFight(3, 5, 1.0F, false, RandomSource.create(3L)))
                < tireTicks(new FishFight(3, 2, 1.0F, false, RandomSource.create(3L))), "a stronger rod tires a fish sooner");
        helper.succeed();
    }

    /** Ticks of steady pumping until a fight's fish tires. */
    private static int tireTicks(FishFight fight) {
        RandomSource random = RandomSource.create(5L);
        int ticks = 0;
        while (!fight.tired() && ticks < 4000) {
            fight.tick(!fight.locked(), random);
            ticks++;
        }
        return ticks;
    }

    /**
     * The fish on the line is drawn by the weight it is hooked at, also when the strike weighs a kind other than the one that came:
     * a heavy fish looks heavy in the water.
     */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void hookedFishDrawnByWeight(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false);
        helper.runAfterDelay(5, () -> {
            TackleEntity tackle = angler.tackle();
            tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
            float weight = tackle.fishWeight();
            float scale = Catches.scale(Items.COD, weight);
            check(helper, weight > 0.0F && Math.abs(tackle.fishScale() - scale) < 1.0E-4F,
                    "a " + weight + " lb cod drawn at " + tackle.fishScale() + ", its weight's " + scale);
            angler.leave(helper);
            helper.succeed();
        });
    }

    /**
     * A fish left on a slack line throws the hook: a few seconds are safe, then a head shake shakes it off; it swims away and the
     * empty float is back in the wait.
     */
    @GameTest(template = "pool", timeoutTicks = 900)
    public static void slackLosesFish(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, false, false);
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            TackleEntity tackle = angler.tackle();
            if (tick[0] == 5) {
                tackle.onLine().hook(List.of(new ItemStack(Items.TROPICAL_FISH)), angler.rod());
            } else if (tick[0] == 5 + FishFight.SLACK_GRACE) {
                check(helper, tackle.state().fighting(), "a few seconds of slack keep the fish on: " + tackle.state());
            }
        });
        helper.succeedWhen(() -> {
            TackleEntity tackle = angler.tackle();
            helper.assertTrue(tick[0] > 5 && tackle.state() == TackleState.WAIT, "still on: " + tackle.state());
            check(helper, tackle.caught().isEmpty() && tackle.onLine().fight() == null, "the hook is empty again");
            angler.leave(helper);
        });
    }

    /**
     * A swimmer standing still in the water by a hooked fish leaves it on; one swimming at it scares it off the hook, and it bolts with
     * the bait. The angler is the swimmer here: in the water a few blocks from the fish.
     */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void swimmerScaresHookedFish(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        int[] tick = {0};
        Vec3[] spot = {null};
        helper.onEachTick(() -> {
            tick[0]++;
            TackleEntity tackle = angler.tackle();
            Player player = angler.player();
            if (tick[0] == 5) {
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
            } else if (tick[0] == 6) {
                spot[0] = waterBeside(helper, tackle.onLine().catchAt(), 2.5D);
                check(helper, spot[0] != null, "water beside the hooked fish");
            }
            if (tick[0] < 6 || !tackle.state().fighting()) {
                return;
            }
            if (tick[0] <= 40) {
                // Standing still in the water: the fish stays on.
                player.setPos(spot[0].x, spot[0].y, spot[0].z);
                if (tick[0] == 40) {
                    check(helper, tackle.onLine().fight() != null, "a swimmer standing still leaves the fish on");
                }
                return;
            }
            Vec3 fish = tackle.onLine().catchAt();
            Vec3 toward = new Vec3(fish.x - player.getX(), 0.0D, fish.z - player.getZ());
            if (toward.length() > 0.5D) {
                Vec3 step = toward.normalize().scale(0.3D);
                player.setPos(player.getX() + step.x, player.getY(), player.getZ() + step.z);
            }
        });
        helper.succeedWhen(() -> {
            TackleEntity tackle = angler.tackle();
            helper.assertTrue(tick[0] > 40 && tackle.state() == TackleState.WAIT, "still on: " + tackle.state());
            check(helper, tackle.onLine().fight() == null && tackle.caught().isEmpty(), "the hook is empty again");
            check(helper, tick[0] < 5 + FishFight.SLACK_GRACE, "scared off, not lost on the slack: tick " + tick[0]);
            angler.leave(helper);
        });
    }

    /**
     * A fish running across the line is turned by the rod swept the other way: the angler turning 4 degrees a tick against its way
     * turns it within the run, and it pays for it in stamina.
     */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void sideRunHeldTurnsFish(GameTestHelper helper) {
        sideRun(helper, true);
    }

    /** Let run across (the angler's look still, the fish drifting across it), it keeps going its way and the run costs it nothing. */
    @GameTest(template = "pool", timeoutTicks = 120)
    public static void sideRunLetGoes(GameTestHelper helper) {
        sideRun(helper, false);
    }

    private static void sideRun(GameTestHelper helper, boolean held) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        int[] tick = {0};
        float[] stamina = {0.0F};
        float[] turnedWith = {-1.0F};
        helper.onEachTick(() -> {
            tick[0]++;
            TackleEntity tackle = angler.tackle();
            Player player = angler.player();
            if (tick[0] == 5) {
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
                tackle.onLine().fight().sideRunNow(1, helper.getLevel().getRandom());
                stamina[0] = tackle.onLine().fight().stamina();
            }
            FishFight fight = tackle.onLine().fight();
            if (tick[0] < 5 || fight == null) {
                return;
            }
            if (!held && tick[0] == 12) {
                // After the strike's own few ticks of reeling, which spend it.
                stamina[0] = fight.stamina();
            }
            if (tick[0] > 5 && fight.side() == 0 && turnedWith[0] < 0.0F) {
                turnedWith[0] = fight.stamina();
            }
            if (held && tick[0] > 6) {
                // Sweeping the rod to the left, against a fish going round to the right.
                player.setYRot(player.getYRot() - 4.0F);
            }
        });
        helper.succeedWhen(() -> {
            FishFight fight = angler.tackle().onLine().fight();
            helper.assertTrue(fight != null && (held ? turnedWith[0] >= 0.0F : tick[0] >= 30), "not yet: " + tick[0]);
            if (held) {
                check(helper, tick[0] < 40, "turned within its run: tick " + tick[0]);
                check(helper, turnedWith[0] < stamina[0] - 0.15F, "turning cost it: " + stamina[0] + " -> " + turnedWith[0]);
            } else {
                check(helper, fight.side() == 1 && angler.tackle().sidePull() == 1 && angler.tackle().sideProgress() == 0.0F,
                        "let go, it still runs across: " + fight.side());
                check(helper, fight.stamina() >= stamina[0] - 1.0E-4F, "running free costs it nothing: " + fight.stamina());
            }
            angler.leave(helper);
        });
    }

    /** A spot in the water {@code distance} level blocks from {@code at}, at its height, or null. */
    private static Vec3 waterBeside(GameTestHelper helper, Vec3 at, double distance) {
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4.0D;
            Vec3 spot = at.add(Math.cos(angle) * distance, 0.0D, Math.sin(angle) * distance);
            if (helper.getLevel().getFluidState(BlockPos.containing(spot)).is(FluidTags.WATER)) {
                return spot;
            }
        }
        return null;
    }

    /** Cranking on against the slipping drag tears the hook out of a fresh fish; a spent fish never gets away. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void forcingTearsHook(GameTestHelper helper) {
        RandomSource random = RandomSource.create(21L);
        FishFight fresh = new FishFight(3, 2, 1.0F, false, random);
        int ticks = 0;
        while (fresh.escape() == null && ticks < 400) {
            fresh.tick(true, random);
            ticks++;
        }
        check(helper, fresh.escape() == FishFight.Escape.TORN, "forced, the hook tears out: " + fresh.escape());
        check(helper, ticks > 20, "only after a good while of forcing: " + ticks + " ticks");
        FishFight spent = new FishFight(3, 2, 1.0F, false, random);
        for (int i = 0; i < 4000 && !spent.tired(); i++) {
            spent.tick(!spent.locked(), random);
        }
        for (int i = 0; i < 400; i++) {
            spent.tick(i < 200, random);
        }
        check(helper, spent.tired() && spent.escape() == null, "a spent fish stays on, forced or slack: " + spent.escape());
        helper.succeed();
    }

    /**
     * Struck and pumped in (use held, let go while the drag slips), a fish is played until it tires, splashes by the bank, is lifted
     * out, hangs on the line and is taken off the hook ({@link TackleEntity#SHOW} ticks); the very catch hooked at the strike then
     * goes straight into the inventory, counted as a fish caught and written into the angler's journal; the rod never wears.
     */
    @GameTest(template = "pool", timeoutTicks = 1600)
    public static void landsHookedCatch(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        helper.runAfterDelay(5, angler.tackle().onLine()::arrive);
        ItemStack[] hooked = {ItemStack.EMPTY};
        boolean[] surfaced = {false};
        boolean[] lifted = {false};
        int[] shown = {0};
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            TackleEntity bobber = angler.tackle();
            if (bobber.isRemoved()) {
                return;
            }
            TackleState phase = bobber.state();
            surfaced[0] |= phase == TackleState.FIGHT && bobber.surfaced();
            lifted[0] |= phase == TackleState.LIFT;
            if (phase == TackleState.LIFT) {
                shown[0]++;
            }
            if (phase == TackleState.TAKE || phase == TackleState.NIBBLE) {
                angler.use();
                hooked[0] = bobber.caught().copy();
            } else if (phase.fighting() && phase != TackleState.LIFT && !bobber.onLine().fight().locked()) {
                angler.reel();
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(angler.tackle().isRemoved(), "still fishing: " + angler.tackle().state());
            check(helper, !hooked[0].isEmpty() && surfaced[0] && lifted[0], "the fish was hooked, surfaced and lifted out: " + hooked[0]);
            check(helper, shown[0] >= Catch.SHOW, "the catch hung on the line to be looked at: " + shown[0] + " ticks");
            check(helper, angler.player().getInventory().hasAnyOf(java.util.Set.of(hooked[0].getItem())),
                    "the landed catch is the hooked one, in the inventory: " + hooked[0]);
            check(helper, items(helper, angler.player()).stream().noneMatch(item -> item.getItem().is(hooked[0].getItem())),
                    "and none is thrown on the ground");
            check(helper, angler.rod().getDamageValue() == 0, "the rod never wears");
            if (hooked[0].is(ItemTags.FISHES)) {
                ServerPlayer player = (ServerPlayer) angler.player();
                check(helper, player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT)) >= 1, "counted as a fish caught");
                check(helper, AnglerProgress.of(player).record(hooked[0].getItem()) != null, "and written into the journal");
            }
            angler.leave(helper);
        });
    }

    /** Ticks of reeling a fight takes to slip its drag, or -1 when it does not within ten seconds. */
    private static int pullTicks(FishFight fight, RandomSource random) {
        for (int i = 1; i <= 200; i++) {
            fight.tick(true, random);
            if (fight.slipping()) {
                return i;
            }
        }
        return -1;
    }

    private static double distance(Anglers.Out angler) {
        Entity fish = angler.tackle().fish();
        Vec3 at = fish != null ? fish.position() : angler.tackle().position();
        return at.subtract(angler.player().position()).horizontalDistance();
    }

    // ---- Helpers the other tests share ----

    /**
     * Items in reach of the angler. The test framework's own stone buttons are left out: one pops off by a structure block when a
     * neighbouring test clears its area, and lands here now and then.
     */
    static List<ItemEntity> items(GameTestHelper helper, Player player) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(4.0D),
                item -> !item.getItem().is(Items.STONE_BUTTON));
    }

    @SuppressWarnings("removal")
    static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
