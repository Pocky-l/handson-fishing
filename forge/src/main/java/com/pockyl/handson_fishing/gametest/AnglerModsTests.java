package com.pockyl.handson_fishing.gametest;

import artifacts.registry.ModGameRules;
import artifacts.registry.ModItems;
import harmonised.pmmo.api.APIUtils;
import harmonised.pmmo.api.enums.EventType;
import harmonised.pmmo.api.enums.ReqType;
import net.mcreator.fishingupgrades.init.FishingupgradesModEnchantments;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.event.entity.player.ItemFishedEvent;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.Artifacts;
import com.pockyl.handson_fishing.compat.FishingUpgrades;
import com.pockyl.handson_fishing.compat.ProjectMmo;
import com.pockyl.handson_fishing.compat.QualityFood;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests that need Artifacts, Quality Food, Project MMO and Fishing Upgrades: the hat helps our rod, and each of the others
 * is told of a catch on it while nobody else is. Registered only when all four are installed ({@link #register});
 * {@code runGameTestServerAnglers} runs these.
 */
@PrefixGameTestTemplate(false)
public final class AnglerModsTests {
    private static final String BATCH = "angler_mods";
    /** Anglers whose rod Project MMO keeps from them, and those whose catch it takes away. */
    private static final Set<UUID> KEPT = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> ROBBED = ConcurrentHashMap.newKeySet();

    private AnglerModsTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (Artifacts.loaded() && QualityFood.loaded() && ProjectMmo.loaded() && FishingUpgrades.loaded()) {
            event.register(AnglerModsTests.class);
        }
    }

    /** Worn, the Angler's Hat adds what its game rules say to Luck of the Sea and Lure, Lure at most to 5; taken off, nothing. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 40)
    public static void anglersHatCountsOnOurRod(GameTestHelper helper) {
        ServerPlayer angler = (ServerPlayer) Anglers.onBank(helper, true);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, false);
        int luck = ModGameRules.ANGLERS_HAT_LUCK_OF_THE_SEA_LEVEL_BONUS.get();
        int lure = ModGameRules.ANGLERS_HAT_LURE_LEVEL_BONUS.get();
        check(helper, luck > 0 && lure > 0, "the hat's game rules give something");
        check(helper, CatchRoll.luck(rod, angler) == 0 && CatchRoll.lureSpeed(rod, angler) == 0, "bareheaded: nothing");
        wear(angler, new ItemStack(ModItems.ANGLERS_HAT.get()));
        check(helper, CatchRoll.luck(rod, angler) == luck, "luck with the hat: " + CatchRoll.luck(rod, angler));
        check(helper, CatchRoll.lureSpeed(rod, angler) == lure, "lure with the hat: " + CatchRoll.lureSpeed(rod, angler));
        rod.enchant(Enchantments.FISHING_LUCK, 3);
        rod.enchant(Enchantments.FISHING_SPEED, 5);
        check(helper, CatchRoll.luck(rod, angler) == 3 + luck, "on top of the rod's own luck: " + CatchRoll.luck(rod, angler));
        check(helper, CatchRoll.lureSpeed(rod, angler) == 5, "lure stops at 5: " + CatchRoll.lureSpeed(rod, angler));
        wear(angler, ItemStack.EMPTY);
        check(helper, CatchRoll.luck(rod, angler) == 3, "taken off, the rod's own is left");
        helper.getLevel().getServer().getPlayerList().remove(angler);
        helper.succeed();
    }

    /** A landed cod keeps its weight and gets a quality, its angler Project MMO's experience; no fished event reaches the bus. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 100)
    public static void catchIsToldToThoseWhoPayForIt(GameTestHelper helper) {
        AtomicInteger events = new AtomicInteger();
        Consumer<ItemFishedEvent> counter = event -> events.incrementAndGet();
        MinecraftForge.EVENT_BUS.addListener(counter);
        landed(helper, player -> player.getAttribute(Attributes.LUCK).setBaseValue(1024.0D), player -> {
            MinecraftForge.EVENT_BUS.unregister(counter);
            ItemStack cod = player.getInventory().items.stream().filter(stack -> stack.is(Items.COD)).findFirst().orElse(ItemStack.EMPTY);
            check(helper, !cod.isEmpty() && Catches.weight(cod) > 0.0D && Catches.stars(cod) > 0, "the cod is weighed: " + cod.getTag());
            check(helper, cod.getTagElement("quality_food") != null && cod.getTagElement("quality_food").getInt("quality") > 0,
                    "and has a quality: " + cod.getTag());
            check(helper, APIUtils.getXp("fishing", player) > 0, "fishing experience: " + APIUtils.getRawXpMap(player));
            check(helper, events.get() == 0, "nobody else is told: " + events.get());
        });
    }

    /** A pack's rule that cancels the catch takes it away whole: no fish, nothing in the journal. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 100)
    public static void catchTakenByAPacksRule(GameTestHelper helper) {
        APIUtils.registerListener(HandsOnFishing.id("test_rule"), EventType.FISH, (event, data) -> {
            CompoundTag answer = new CompoundTag();
            answer.putBoolean(APIUtils.IS_CANCELLED, event instanceof ItemFishedEvent fished && ROBBED.contains(fished.getEntity().getUUID()));
            return answer;
        });
        landed(helper, player -> ROBBED.add(player.getUUID()), player -> {
            check(helper, player.getInventory().countItem(Items.COD) == 0, "no fish");
            check(helper, AnglerProgress.of(player).catches() == 0, "none in the journal");
        });
    }

    /** A rod Project MMO keeps from an angler does not cast; the same rod casts for another. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 40)
    public static void rodKeptByProjectMmoDoesNotCast(GameTestHelper helper) {
        APIUtils.registerActionPredicate(HandsOnFishing.id("rod"), ReqType.TOOL, (player, stack) -> !KEPT.contains(player.getUUID()));
        ServerPlayer angler = (ServerPlayer) Anglers.onBank(helper, true);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        angler.setItemInHand(InteractionHand.MAIN_HAND, rod);
        KEPT.add(angler.getUUID());
        rod.use(angler.level(), angler, InteractionHand.MAIN_HAND);
        check(helper, AnglerLink.of(angler) == null, "kept from the angler: no cast");
        KEPT.remove(angler.getUUID());
        rod.use(angler.level(), angler, InteractionHand.MAIN_HAND);
        check(helper, AnglerLink.of(angler) != null, "allowed: it casts");
        AnglerLink.of(angler).discard();
        helper.getLevel().getServer().getPlayerList().remove(angler);
        helper.succeed();
    }

    /** Each of Fishing Upgrades' enchantments on our rod brings something up in forty catches; a plain rod nothing. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 40)
    public static void upgradesEnchantmentsWorkOnOurRod(GameTestHelper helper) {
        ServerPlayer angler = (ServerPlayer) Anglers.onBank(helper, true);
        ItemStack plain = new ItemStack(FishingItems.ROD.get());
        angler.setItemInHand(InteractionHand.MAIN_HAND, plain);
        check(helper, extras(helper, angler) == 0, "nothing with a plain rod");
        for (var enchantment : List.of(FishingupgradesModEnchantments.MORE_FISH, FishingupgradesModEnchantments.MEAT_GATHERING,
                FishingupgradesModEnchantments.ORE_MAGNET, FishingupgradesModEnchantments.TRASHY)) {
            ItemStack rod = plain.copy();
            check(helper, enchantment.get().canEnchant(rod), enchantment.getId() + " goes on our rod");
            rod.enchant(enchantment.get(), 1);
            angler.setItemInHand(InteractionHand.MAIN_HAND, rod);
            check(helper, extras(helper, angler) > 0, enchantment.getId() + " brings something up");
        }
        helper.getLevel().getServer().getPlayerList().remove(angler);
        helper.succeed();
    }

    /** What lies about after forty catches, cleared away. */
    private static int extras(GameTestHelper helper, ServerPlayer angler) {
        for (int i = 0; i < 40; i++) {
            FishingUpgrades.landed(angler);
        }
        List<ItemEntity> lying = helper.getLevel().getEntitiesOfClass(ItemEntity.class, angler.getBoundingBox().inflate(1.0D));
        lying.forEach(ItemEntity::discard);
        return lying.size();
    }

    private static void wear(ServerPlayer angler, ItemStack hat) {
        CuriosApi.getCuriosInventory(angler).orElseThrow(IllegalStateException::new).setEquippedCurio("head", 0, hat);
    }

    /** A cod landed by an angler made ready by {@code before}. */
    private static void landed(GameTestHelper helper, Consumer<ServerPlayer> before, Consumer<ServerPlayer> after) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        before.accept(player);
        angler.tackle().onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
        angler.tackle().to(TackleState.LIFT);
        helper.runAfterDelay(24, angler::use);
        helper.runAfterDelay(80, () -> {
            check(helper, angler.tackle().isRemoved(), "it was landed");
            after.accept(player);
            angler.leave(helper);
            helper.succeed();
        });
    }
}
