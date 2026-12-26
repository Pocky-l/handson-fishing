package com.pockyl.handson_fishing.gametest;

import artifacts.registry.ModItems;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;

import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.CatchRoll;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game test that needs Artifacts: its hat helps our rod. Registered only when it is installed ({@link FishingGameTests});
 * {@code runGameTestServerArtifacts} runs it.
 */
public final class ArtifactsTests {
    private ArtifactsTests() {
    }

    /** Worn, the Angler's Hat adds a level (its own default) to Luck of the Sea and to Lure through vanilla's count of them, Lure at most to 5; taken off, nothing. */
    @GameTest(template = "pool", batch = "artifacts", timeoutTicks = 40)
    public static void anglersHatCountsOnOurRod(GameTestHelper helper) {
        ServerPlayer angler = (ServerPlayer) Anglers.onBank(helper, true);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, false);
        int luck = 1;
        int lure = 1;
        check(helper, CatchRoll.luck(rod, angler) == 0 && CatchRoll.lureSpeed(rod, angler) == 0, "bareheaded: nothing");
        angler.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.ANGLERS_HAT.value()));
        check(helper, CatchRoll.luck(rod, angler) == luck, "luck with the hat: " + CatchRoll.luck(rod, angler));
        check(helper, CatchRoll.lureSpeed(rod, angler) == lure, "lure with the hat: " + CatchRoll.lureSpeed(rod, angler));
        rod.enchant(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA), 3);
        rod.enchant(Anglers.enchantment(helper, Enchantments.LURE), 5);
        check(helper, CatchRoll.luck(rod, angler) == 3 + luck, "on top of the rod's own luck: " + CatchRoll.luck(rod, angler));
        check(helper, CatchRoll.lureSpeed(rod, angler) == 5, "lure stops at 5: " + CatchRoll.lureSpeed(rod, angler));
        angler.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        check(helper, CatchRoll.luck(rod, angler) == 3, "taken off, the rod's own is left");
        helper.getLevel().getServer().getPlayerList().remove(angler);
        helper.succeed();
    }
}
