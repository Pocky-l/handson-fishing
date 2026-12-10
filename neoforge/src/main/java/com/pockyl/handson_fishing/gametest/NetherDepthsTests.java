package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.NetherDepths;

import java.util.List;

/**
 * The game tests that need Nether Depths Upgrade: its fish of the Nether come to a lava roll there, and nowhere else. Registered
 * only when it is installed ({@link #register}); {@code runGameTestServerNetherDepths} runs these.
 */
@PrefixGameTestTemplate(false)
public final class NetherDepthsTests {
    private NetherDepthsTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (NetherDepths.loaded()) {
            event.register(NetherDepthsTests.class);
        }
    }

    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void netherLavaGivesItsFish(GameTestHelper helper) {
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "the Nether is there");
        for (int i = 0; i < 20; i++) {
            List<ItemStack> fish = NetherDepths.fish(nether, params(nether));
            helper.assertTrue(fish.size() == 1 && fish.get(0).is(ItemTags.FISHES)
                    && BuiltInRegistries.ITEM.getKey(fish.get(0).getItem()).getNamespace().equals(NetherDepths.MOD_ID),
                    "Nether lava gives one of its fish, not " + fish);
        }
        helper.assertTrue(NetherDepths.fish(helper.getLevel(), params(helper.getLevel())).isEmpty(),
                "outside the Nether its lava has no fish for our rod");
        helper.succeed();
    }

    private static LootParams params(ServerLevel level) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .create(LootContextParamSets.FISHING);
    }
}
