package com.pockyl.handson_fishing.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.Fillets;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.life.Startle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.CatchWeights;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.SwimmerPanicGoal;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * Fish killed by hand: a sword kill drops the smallest fish of its kind, a hooked fish cannot be hurt and runs instead, a fish let
 * go drops nothing and pays nothing caught again, and fish dart away from a swimmer.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ByHandTests {
    private ByHandTests() {
    }

    /** A fish killed with a sword drops the smallest of its kind: one star, one fillet (with Aquaculture), no bone meal. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void swordKillDropsSmallFish(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
        Item cod = Items.COD;
        AbstractFish fish = fish(helper, cod);
        // Joined: Project MMO's own answer to a hit takes nobody else.
        Player player = Anglers.onBank(helper, true);
        fish.hurt(helper.getLevel().damageSources().playerAttack(player), 100.0F);
        helper.runAfterDelay(2, () -> {
            List<ItemEntity> drops = drops(helper);
            ItemStack dropped = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(cod)).findFirst().orElse(ItemStack.EMPTY);
            check(helper, !dropped.isEmpty(), "the killed fish drops its kind: " + drops);
            // Fillets are Aquaculture's: without it, none.
            int fillets = Aquaculture.loaded() ? 1 : 0;
            check(helper, Catches.stars(dropped) == 1 && Catches.weight(dropped) == Catches.minWeight(cod)
                    && Fillets.left(dropped, false) == fillets, "the smallest of its kind, " + fillets + " fillet: " + dropped.getComponents());
            check(helper, drops.stream().noneMatch(drop -> drop.getItem().is(Items.BONE_MEAL)), "no bone meal");
            helper.getLevel().getServer().getPlayerList().remove((ServerPlayer) player);
            helper.succeed();
        });
    }

    /** A hooked fish cannot be hurt: a hit makes it run, the fight goes on. */
    @GameTest(template = "pool", timeoutTicks = 60)
    public static void hookedFishSurvivesAttack(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false, true);
        TackleEntity tackle = angler.tackle();
        helper.runAfterDelay(5, () -> {
            tackle.onLine().somethingComes(List.of(new ItemStack(Items.COD)));
            LiveFish live = tackle.onLine().liveFish();
            check(helper, live != null, "a cod came to the hook");
            // Struck, it bolts; stopped to rest a long while, so a run after the hit is the hit's.
            tackle.onLine().hook(List.of(new ItemStack(Items.TROPICAL_FISH)), angler.rod());
            tackle.onLine().fight().restNow();
            check(helper, tackle.state() == TackleState.FIGHT && !tackle.onLine().fight().running(), "hooked, resting");
            boolean hurt = live.entity().hurt(helper.getLevel().damageSources().playerAttack(angler.player()), 100.0F);
            check(helper, !hurt && live.alive() && tackle.onLine().fight().running(), "the hit made it run, unhurt");
            angler.leave(helper);
            helper.succeed();
        });
    }

    /** A fish let go drops nothing when killed; landed again, it pays no experience and letting it go again pays nothing. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void letGoFishGivesNothing(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
        AbstractFish fish = fish(helper, Items.COD);
        LiveFish.markLetGo(fish);
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        fish.hurt(helper.getLevel().damageSources().playerAttack(player), 100.0F);
        int before = AnglerProgress.of(player).xp();
        ItemStack again = new ItemStack(Items.COD);
        CatchWeights.landed(player, again, new CatchWeights.Weighed(80.0D, 0.4D, false, 3, true));
        check(helper, AnglerProgress.of(player).xp() == before && Catches.again(again), "caught again: no experience");
        ItemStack fresh = new ItemStack(Items.COD);
        CatchWeights.landed(player, fresh, new CatchWeights.Weighed(80.0D, 0.4D, false, 3, false));
        check(helper, AnglerProgress.of(player).xp() > before && !Catches.again(fresh), "a fresh one pays");
        helper.runAfterDelay(2, () -> {
            check(helper, drops(helper).isEmpty(), "the fish let go dropped nothing: " + drops(helper));
            helper.getLevel().getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }

    /** A fish near a player in the water darts away; a player on the bank is no swimmer. */
    @GameTest(template = "pool", timeoutTicks = 80)
    public static void swimmerScaresFish(GameTestHelper helper) {
        Anglers.pour(helper);
        Anglers.deepen(helper);
        AbstractFish fish = fish(helper, Items.COD);
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        check(helper, !SwimmerPanicGoal.swimming(helper.getLevel(), player), "on the bank: no swimmer");
        Vec3 in = helper.absoluteVec(new Vec3(3.5D, 1.0D, 5.5D));
        player.teleportTo(helper.getLevel(), in.x, in.y, in.z, 0.0F, 0.0F);
        check(helper, SwimmerPanicGoal.swimming(helper.getLevel(), player), "in the water: a swimmer");
        helper.succeedWhen(() -> {
            // Its own flight, or the burst of a startled fish (life), whichever it began.
            boolean darts = fish.goalSelector.getAvailableGoals().stream().filter(net.minecraft.world.entity.ai.goal.WrappedGoal::isRunning)
                    .anyMatch(goal -> goal.getGoal() instanceof SwimmerPanicGoal || goal.getGoal() instanceof Startle);
            check(helper, darts, "the fish has not darted yet");
            helper.getLevel().getServer().getPlayerList().remove(player);
        });
    }

    private static AbstractFish fish(GameTestHelper helper, Item kind) {
        Entity created = LiveFish.typeOf(kind).orElseThrow().create(helper.getLevel());
        AbstractFish fish = (AbstractFish) created;
        Vec3 at = helper.absoluteVec(new Vec3(5.5D, 0.5D, 5.5D));
        fish.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        helper.getLevel().addFreshEntity(fish);
        return fish;
    }

    private static List<ItemEntity> drops(GameTestHelper helper) {
        // The pool only: the tests around run at the same time.
        Vec3 middle = helper.absoluteVec(new Vec3(5.5D, 1.0D, 5.5D));
        AABB area = new AABB(middle, middle).inflate(5.0D, 3.0D, 5.0D);
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area);
    }
}
