package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;
import java.util.function.Consumer;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/** The angler gone while the catch swings in to them: there is always one of it, with them or where they died. */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LandingTests {
    private LandingTests() {
    }

    /** Logged out with the catch in the air: it is saved with them, and nothing lies about. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void leavingTakesTheCatchAlong(GameTestHelper helper) {
        gone(helper, player -> helper.getLevel().getServer().getPlayerList().remove(player), player -> {
            check(helper, count(player, Items.COD) == 1 && lying(helper, Items.COD) == 0, "one, in the inventory: " + count(player, Items.COD));
            ServerPlayer back = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), player.getGameProfile(),
                    net.minecraft.server.level.ClientInformation.createDefault());
            helper.getLevel().getServer().getPlayerList().load(back);
            check(helper, count(back, Items.COD) == 1, "and saved so: " + count(back, Items.COD));
        });
    }

    /** Dead with the catch in the air: it lies where they died, and their journal has it. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void deathDropsTheCatch(GameTestHelper helper) {
        gone(helper, player -> player.kill(), player -> check(helper, !player.isAlive() && count(player, Items.COD) == 0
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
        gone(helper, player -> player.teleportTo(helper.getLevel().getServer().getLevel(Level.END), 500.5D, 100.0D, 500.5D, 0.0F, 0.0F),
                player -> check(helper, player.level() != helper.getLevel() && count(player, Items.COD) == 1 && lying(helper, Items.COD) == 0,
                        "one, in the inventory: " + count(player, Items.COD)));
    }

    /** Out of the End by its portal the old player is removed, alive, and the inventory copied to the new one: it is in there. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void endPortalTheCatchComesAlong(GameTestHelper helper) {
        gone(helper, player -> helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION), player ->
                check(helper, count(player, Items.COD) == 1 && lying(helper, Items.COD) == 0,
                        "one, in the inventory: " + count(player, Items.COD)));
    }

    /** A cod in the lift, and {@code goes} happens to its angler: it is landed once, and {@code after} looks where. */
    private static void gone(GameTestHelper helper, Consumer<ServerPlayer> goes, Consumer<ServerPlayer> after) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        angler.tackle().onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
        angler.tackle().to(TackleState.LIFT);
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

    private static int count(Player player, Item kind) {
        return player.getInventory().countItem(kind);
    }

    private static List<ItemEntity> items(GameTestHelper helper, Item kind) {
        AABB around = AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(-2, -1, -2)), helper.absolutePos(new BlockPos(12, 5, 12)));
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, around, item -> item.getItem().is(kind));
    }

    private static int lying(GameTestHelper helper, Item kind) {
        return items(helper, kind).stream().mapToInt(item -> item.getItem().getCount()).sum();
    }
}
