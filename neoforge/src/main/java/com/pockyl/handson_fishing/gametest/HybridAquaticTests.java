package com.pockyl.handson_fishing.gametest;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.HybridAquatic;
import com.pockyl.handson_fishing.compat.hybridaquatic.HybridAquaticTackle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.CastGuard;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Stat;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * The game tests that need Hybrid Aquatic: its five hooks on our rod, what each does there, and the two that call a creature up at
 * the strike. Registered only when it is installed ({@link #register}); {@code runGameTestServerHybridAquatic} runs these.
 */
@PrefixGameTestTemplate(false)
public final class HybridAquaticTests {
    private static final String NS = HybridAquaticTackle.NS;

    private HybridAquaticTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (HybridAquatic.loaded()) {
            event.register(HybridAquaticTests.class);
        }
    }

    /**
     * Its five hooks go on our hook slot, each drawn with its own model and giving what it does in our terms; the barbed hook's
     * shorter wait comes by day only, the glowing one's at night only; its own lines on how its rods take them leave the tooltip.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty")
    public static void hybridAquaticHooksOnOurRod(GameTestHelper helper) {
        Map<String, String> features = Map.of("barbed_hook", HybridAquaticTackle.DAY_BITE, "glowing_hook", HybridAquaticTackle.NIGHT_BITE,
                "creepermagnet_hook", HybridAquaticTackle.CALLS_CREEPER, "ominous_hook", HybridAquaticTackle.CALLS_KARKINOS);
        for (String path : List.of("barbed_hook", "glowing_hook", "magnetic_hook", "creepermagnet_hook", "ominous_hook")) {
            ItemStack hook = new ItemStack(Anglers.item(NS, path));
            check(helper, !hook.isEmpty() && Tackle.fits(RodTackle.HOOK, hook), "its " + path + " fits our hook slot");
            check(helper, Tackle.hook(hook).equals(HybridAquaticTackle.kindOf(path)), "its " + path + " is drawn with its own hook");
            String feature = features.get(path);
            check(helper, feature == null || TackleTable.of(hook).features().contains(feature), "its " + path + " says what it does");
            for (Component line : hook.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), null, TooltipFlag.NORMAL)) {
                check(helper, !(line.getContents() instanceof TranslatableContents text && text.getKey().startsWith("item." + NS + ".")
                        && text.getKey().contains(".description")), "its " + path + " keeps no line of its own rods: " + line.getString());
            }
        }
        ItemStack magnetic = new ItemStack(Anglers.item(NS, "magnetic_hook"));
        check(helper, TackleTable.of(magnetic).get(Stat.LUCK) == 2 && TackleTable.of(magnetic).get(Stat.STEALTH) == -1,
                "the magnetic hook brings luck and fish mind it");
        List<String> barbed = TackleTable.of(new ItemStack(Anglers.item(NS, "barbed_hook"))).features();
        List<String> glowing = TackleTable.of(new ItemStack(Anglers.item(NS, "glowing_hook"))).features();
        check(helper, HybridAquaticTackle.waitScale(barbed, true, false) < 1.0F && HybridAquaticTackle.waitScale(barbed, false, true) == 1.0F,
                "the barbed hook waits shorter by day only");
        check(helper, HybridAquaticTackle.waitScale(glowing, false, true) < 1.0F && HybridAquaticTackle.waitScale(glowing, true, false) == 1.0F,
                "the glowing hook waits shorter at night only");
        check(helper, HybridAquaticTackle.waitScale(List.of(), true, false) == 1.0F, "no hook of its: the wait as it is");
        helper.succeed();
    }

    /** At the strike the ominous hook calls Karkinos out of the water instead of the catch. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void ominousHookCallsKarkinos(GameTestHelper helper) {
        callsUp(helper, "ominous_hook", id(NS, "karkinos"));
    }

    /** At the strike the CreeperMagnet hook calls a creeper out of the water instead of the catch. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void creeperMagnetHookCallsCreeper(GameTestHelper helper) {
        callsUp(helper, "creepermagnet_hook", id("minecraft", "creeper"));
    }

    /**
     * Something takes the bait under {@code hookPath}; the strike brings up the creature {@code creature} at the float, thrown at
     * the angler, and nothing is hooked: the line comes in, the hook is used up and the bait comes back less the one taken.
     */
    private static void callsUp(GameTestHelper helper, String hookPath, ResourceLocation creature) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, false, true);
        if (angler.player() instanceof ServerPlayer player) {
            player.setGameMode(GameType.SURVIVAL);
        }
        ItemStack rod = angler.rod();
        ItemStackHandler slots = RodTackle.slots(rod);
        slots.setStackInSlot(RodSlots.HOOK, new ItemStack(Anglers.item(NS, hookPath)));
        slots.setStackInSlot(RodSlots.BAIT, new ItemStack(Items.BREAD, 3));
        TackleEntity tackle = angler.tackle();
        helper.runAfterDelay(5, () -> {
            tackle.onLine().somethingComes(List.of(new ItemStack(Items.STICK)));
            check(helper, tackle.state() == TackleState.SNAG, "something took the bait");
            check(helper, !angler.useTaken(), "nothing is hooked: the rod takes the line back");
            check(helper, CastGuard.held(angler.player()), "and the button still held casts no second line");
            AABB around = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16.0D);
            List<Entity> called = helper.getLevel().getEntities((Entity) null, around,
                    entity -> creature.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())));
            check(helper, called.size() == 1, "one " + creature + " came up, " + called.size() + " seen");
            Entity up = called.get(0);
            Vec3 toAngler = angler.player().position().subtract(up.position());
            check(helper, up.getDeltaMovement().dot(toAngler) > 0.0D && up.getDeltaMovement().y > 0.0D, "thrown at the angler");
            check(helper, RodTackle.get(rod, RodSlots.HOOK).isEmpty(), "the hook is used up");
            check(helper, RodTackle.get(rod, RodSlots.BAIT).isEmpty() && angler.player().getInventory().countItem(Items.BREAD) == 2,
                    "the bait came back, one taken: " + angler.player().getInventory().countItem(Items.BREAD));
            called.forEach(Entity::discard);
            angler.leave(helper);
            helper.succeed();
        });
    }

    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }
}
