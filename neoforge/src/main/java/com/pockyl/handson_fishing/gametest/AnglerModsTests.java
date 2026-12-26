package com.pockyl.handson_fishing.gametest;

import artifacts.registry.ModItems;
import de.cadentem.quality_food.util.QualityUtils;
import harmonised.pmmo.api.APIUtils;
import harmonised.pmmo.api.enums.EventType;
import harmonised.pmmo.api.enums.ReqType;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.compat.ProjectMmo;
import com.pockyl.handson_fishing.compat.QualityFood;
import com.pockyl.handson_fishing.look.RodMaterial;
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
 * The game tests that need Artifacts, Quality Food and Project MMO: the hat helps our rod, and each of the others is told of a catch on
 * it while nobody else is. Registered only when all three are installed ({@link #register});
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
        if (ModList.get().isLoaded("artifacts") && QualityFood.loaded() && ProjectMmo.loaded()) {
            event.register(AnglerModsTests.class);
        }
    }

    /** Worn, the Angler's Hat adds a level (its own default) to Luck of the Sea and to Lure through vanilla's count of them, Lure at most to 5; taken off, nothing. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", batch = BATCH, timeoutTicks = 40)
    public static void anglersHatCountsOnOurRod(GameTestHelper helper) {
        ServerPlayer angler = (ServerPlayer) Anglers.onBank(helper, true);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, false);
        int luck = 1;
        int lure = 1;
        check(helper, CatchRoll.luck(rod, angler) == 0 && CatchRoll.lureSpeed(rod, angler) == 0, "bareheaded: nothing");
        wear(angler, new ItemStack(ModItems.ANGLERS_HAT.value()));
        check(helper, CatchRoll.luck(rod, angler) == luck, "luck with the hat: " + CatchRoll.luck(rod, angler));
        check(helper, CatchRoll.lureSpeed(rod, angler) == lure, "lure with the hat: " + CatchRoll.lureSpeed(rod, angler));
        rod.enchant(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA), 3);
        rod.enchant(Anglers.enchantment(helper, Enchantments.LURE), 5);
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
        NeoForge.EVENT_BUS.addListener(counter);
        landed(helper, player -> player.getAttribute(Attributes.LUCK).setBaseValue(1024.0D), player -> {
            NeoForge.EVENT_BUS.unregister(counter);
            ItemStack cod = player.getInventory().items.stream().filter(stack -> stack.is(Items.COD)).findFirst().orElse(ItemStack.EMPTY);
            check(helper, !cod.isEmpty() && Catches.weight(cod) > 0.0D && Catches.stars(cod) > 0, "the cod is weighed: " + cod.getComponentsPatch());
            check(helper, QualityUtils.getQuality(cod).level() > 0,
                    "and has a quality: " + cod.getComponentsPatch());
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
