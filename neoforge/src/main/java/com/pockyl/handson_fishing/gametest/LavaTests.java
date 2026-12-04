package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.LavaRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.pockyl.handson_fishing.tackle.WaterSurface;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Lava fishing ({@code lava-fishing.md}) without any mod that brings a lava-proof hook: lava turns a plain hook back. The pool and
 * the cast here serve the tests of the mods that bring one ({@link LavaFishingTests}, {@link TideTests}).
 */
@PrefixGameTestTemplate(false)
public final class LavaTests {
    private LavaTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        event.register(LavaTests.class);
    }

    /** A plain hook cast onto lava never settles there: it hisses, the line comes back at once, and the rod stays whole. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 120)
    public static void lavaTurnsAPlainHookBack(GameTestHelper helper) {
        ItemStack hook = new ItemStack(FishingItems.IRON_HOOK.get());
        Cast cast = castOnLava(helper, hook);
        if (cast == null) {
            return;
        }
        check(helper, !LavaRoll.fishes(cast.rod()), "an iron hook does not fish lava");
        helper.onEachTick(() -> {
            check(helper, cast.tackle().state() != TackleState.WAIT, "the plain hook settled on lava");
            if (cast.tackle().isRemoved()) {
                check(helper, AnglerLink.of(cast.player()) == null, "the line is in");
                check(helper, cast.player().getMainHandItem() == cast.rod() && !RodTackle.get(cast.rod(), RodTackle.HOOK).isEmpty(),
                        "the rod and its hook are kept");
                helper.succeed();
            }
        });
    }

    /** A cast: the angler, the rod in hand and the tackle it threw. */
    record Cast(Player player, ItemStack rod, TackleEntity tackle) {
    }

    /**
     * The test pool filled with lava a block deep ({@link #pourLava}), and a pole cast onto it with
     * {@code hook} on the line; null (the test failed) when nothing was cast.
     */
    static Cast castOnLava(GameTestHelper helper, ItemStack hook) {
        pourLava(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, false, true);
        RodTackle.slots(rod).setStackInSlot(RodSlots.HOOK, hook);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.stopUsingItem();
        TackleEntity tackle = AnglerLink.of(player);
        if (tackle == null) {
            helper.fail("The pole cast nothing");
            return null;
        }
        Cast cast = new Cast(player, player.getMainHandItem(), tackle);
        helper.runAtTickTime(110, () -> helper.fail("Still out after 110 ticks: " + tackle.state() + " at " + tackle.position()
                + " in " + helper.getLevel().getBlockState(tackle.blockPosition()) + ", over "
                + helper.getLevel().getBlockState(tackle.blockPosition().below())));
        return cast;
    }

    /** A cast onto lava that settles: the float lies at the lava's surface, still, from tick to tick. */
    static void floatRidesLava(GameTestHelper helper, ItemStack hook) {
        Cast cast = castOnLava(helper, hook);
        if (cast == null) {
            return;
        }
        check(helper, LavaRoll.fishes(cast.rod()), "the hook fishes lava");
        TackleEntity tackle = cast.tackle();
        Vec3[] last = {null};
        int[] still = {0};
        helper.onEachTick(() -> {
            if (tackle.isRemoved()) {
                helper.fail("The cast ended by itself in " + tackle.state());
                return;
            }
            if (tackle.state() != TackleState.WAIT) {
                return;
            }
            check(helper, WaterSurface.onLava(helper.getLevel(), tackle.blockPosition()), "the float is on lava");
            double rest = WaterSurface.at(helper.getLevel(), tackle.position().add(0.0D, 0.2D, 0.0D)) - TackleEntity.SIT;
            check(helper, Math.abs(tackle.getY() - rest) < 1.0E-3D, "the float lies at the surface: " + tackle.getY() + " against " + rest);
            if (last[0] != null) {
                check(helper, tackle.position().distanceTo(last[0]) < 1.0E-6D, "the float lies still");
            }
            last[0] = tackle.position();
            if (++still[0] >= 20) {
                tackle.discard();
                helper.succeed();
            }
        });
    }

    /** A tackle with {@code hook} lying on the lava pool, five blocks out on a reel: for rolling what comes. */
    static Anglers.Out onLava(GameTestHelper helper, ItemStack hook) {
        pourLava(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        RodTackle.slots(rod).setStackInSlot(RodSlots.HOOK, hook);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        Vec3 out = helper.absoluteVec(new Vec3(5.5D, 1.85D, 5.5D));
        TackleEntity tackle = TackleEntity.placed(player, rod, out, TackleState.WAIT);
        check(helper, WaterSurface.onLava(helper.getLevel(), tackle.blockPosition()), "the tackle lies on lava: "
                + helper.getLevel().getBlockState(tackle.blockPosition()) + " at " + tackle.position());
        return new Anglers.Out(player, tackle);
    }

    /** As {@link Anglers#pour}, with lava: never water first, which lava would turn to obsidian. */
    static void pourLava(GameTestHelper helper) {
        for (int x = 0; x <= 10; x++) {
            for (int z = 0; z <= 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                helper.setBlock(x, 1, z, Blocks.LAVA);
            }
        }
    }
}
