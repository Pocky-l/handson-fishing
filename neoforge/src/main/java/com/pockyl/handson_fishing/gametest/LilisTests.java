package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.LilisLuckyLures;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.TackleEntity;

/**
 * The game tests that need Lili's Lucky Lures: a catch hooked by one of its fish pools brings up the pool's loot too. Registered
 * only when it is installed ({@link #register}); {@code runGameTestServerLilis} runs these.
 */
@PrefixGameTestTemplate(false)
public final class LilisTests {
    private LilisTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (LilisLuckyLures.loaded()) {
            event.register(LilisTests.class);
        }
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool")
    public static void fishPoolGivesItsLoot(GameTestHelper helper) {
        Anglers.Out out = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        Player angler = out.player();
        TackleEntity tackle = out.tackle();
        Vec3 far = tackle.position().add(0.0D, 0.0D, -4.0D);
        LilisLuckyLures.landed(far, angler);
        helper.assertTrue(pufferOrTropical(angler) == 0, "no fish pool there: nothing of its own");
        Entity pool = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath(LilisLuckyLures.MOD_ID, "ocean_fish_pool"))
                .create(helper.getLevel());
        helper.assertTrue(pool != null, "an ocean fish pool is made");
        pool.setPos(tackle.getX(), tackle.getY(), tackle.getZ());
        helper.getLevel().addFreshEntity(pool);
        LilisLuckyLures.landed(tackle.position(), angler);
        helper.assertTrue(pufferOrTropical(angler) > 0, "a catch hooked in an ocean fish pool brings up its fish too");
        LilisLuckyLures.landed(tackle.position(), angler);
        LilisLuckyLures.landed(tackle.position(), angler);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(pool.isRemoved(), "after three catches the pool is gone, as with a vanilla hook");
            pool.discard();
            helper.succeed();
        });
    }

    private static int pufferOrTropical(Player angler) {
        return angler.getInventory().countItem(Items.PUFFERFISH) + angler.getInventory().countItem(Items.TROPICAL_FISH);
    }
}
