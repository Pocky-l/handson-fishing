package com.pockyl.handson_fishing.gametest;

import de.cadentem.quality_food.util.QualityUtils;
import harmonised.pmmo.api.APIUtils;
import harmonised.pmmo.api.enums.ReqType;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.AnglerProgress;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.tackle.AnglerLink;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests that need Quality Food and Project MMO: each is told of a catch on our rod while nobody else is. Registered only
 * when both are installed ({@link FishingGameTests});
 * {@code runGameTestServerAnglers} runs these.
 */
public final class AnglerModsTests {
    private static final String BATCH = "angler_mods";
    /** Anglers whose rod Project MMO keeps from them. */
    private static final Set<UUID> KEPT = ConcurrentHashMap.newKeySet();
    private static boolean ruled;

    private AnglerModsTests() {
    }

    /** A landed cod keeps its weight and gets a quality, its angler Project MMO's experience; no fished event reaches the bus. */
    @GameTest(template = "pool", batch = BATCH, timeoutTicks = 100)
    public static void catchIsToldToThoseWhoPayForIt(GameTestHelper helper) {
        AtomicInteger events = new AtomicInteger();
        Consumer<ItemFishedEvent> counter = event -> events.incrementAndGet();
        NeoForge.EVENT_BUS.addListener(counter);
        landed(helper, player -> player.getAttribute(Attributes.LUCK).setBaseValue(1024.0D), player -> {
            NeoForge.EVENT_BUS.unregister(counter);
            ItemStack cod = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(Items.COD)).findFirst().orElse(ItemStack.EMPTY);
            check(helper, !cod.isEmpty() && Catches.weight(cod) > 0.0D && Catches.stars(cod) > 0, "the cod is weighed: " + cod.getComponentsPatch());
            check(helper, QualityUtils.getQuality(cod).level() > 0,
                    "and has a quality: " + cod.getComponentsPatch());
            check(helper, APIUtils.getXp("fishing", player) > 0, "fishing experience: " + APIUtils.getRawXpMap(player));
            check(helper, events.get() == 0, "nobody else is told: " + events.get());
        });
    }

    /**
     * A pack's rule that cancels the catch takes it away whole: no fish, nothing in the journal. Here the rod is kept from the angler
     * once the fish is on: Project MMO for Minecraft 26 drops what a listener of its own API answers, and cancels by its rules only.
     */
    @GameTest(template = "pool", batch = BATCH, timeoutTicks = 100)
    public static void catchTakenByAPacksRule(GameTestHelper helper) {
        rule();
        landed(helper, player -> KEPT.add(player.getUUID()), player -> {
            check(helper, player.getInventory().countItem(Items.COD) == 0, "no fish");
            check(helper, AnglerProgress.of(player).catches() == 0, "none in the journal");
        });
    }

    /** A rod Project MMO keeps from an angler does not cast; the same rod casts for another. */
    @GameTest(template = "pool", batch = BATCH, timeoutTicks = 40)
    public static void rodKeptByProjectMmoDoesNotCast(GameTestHelper helper) {
        rule();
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

    private static synchronized void rule() {
        if (!ruled) {
            ruled = true;
            APIUtils.registerActionPredicate(HandsOnFishing.id("rod"), ReqType.TOOL, (player, stack) -> !KEPT.contains(player.getUUID()));
        }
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
