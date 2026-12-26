package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.FishTraits;
import com.pockyl.handson_fishing.compat.CatchEffects;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.compat.LandedCatch;
import com.pockyl.handson_fishing.compat.Starcatcher;
import com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.BlankMaterials;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.rod.RodSkins;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.rod.Tackle;
import com.pockyl.handson_fishing.rod.TackleStats;
import com.pockyl.handson_fishing.rod.TackleTable;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests of what Starcatcher gives besides its fish of the water, on our rod: its catches that are no fish (boots, shells,
 * trophies, a message in a bottle, its creeper), a fish brought home alive in a bucket, the tournament's score, what its hats do,
 * and its fish of the air on a cloud float. Registered with {@link StarcatcherTests}; {@code runGameTestServerStarcatcher} runs
 * these.
 */
@PrefixGameTestTemplate(false)
public final class StarcatcherCatchTests {
    private StarcatcherCatchTests() {
    }

    /**
     * What Starcatcher lists as a fish but is none (a boot, a shell, a trophy) is not weighed and comes as a snag, never as a fish
     * that fights.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void starcatcherJunkSnags(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        for (String name : List.of("boot", "clam", "trophy_copper")) {
            Item kind = Anglers.item(Starcatcher.MOD_ID, name);
            check(helper, kind != Items.AIR && FishTraits.of(kind) == null && Catches.maxWeight(kind) == 0.0D,
                    "its " + name + " is no fish to weigh");
        }
        Map<String, Integer> kinds = new TreeMap<>();
        for (int i = 0; i < 3000; i++) {
            List<ItemStack> loot = CatchRoll.roll(angler.tackle());
            if (!loot.isEmpty() && !loot.get(0).is(ItemTags.FISHES)
                    && BuiltInRegistries.ITEM.getKey(loot.get(0).getItem()).getNamespace().equals(Starcatcher.MOD_ID)) {
                kinds.merge(BuiltInRegistries.ITEM.getKey(loot.get(0).getItem()).toString(), 1, Integer::sum);
            }
        }
        HandsOnFishing.LOGGER.info("Starcatcher's catches that are no fish, rolled in the test pool: {}", kinds);
        angler.tackle().onLine().somethingComes(List.of(new ItemStack(Anglers.item(Starcatcher.MOD_ID, "boot"))));
        check(helper, angler.tackle().state() == TackleState.SNAG, "its boot snags the hook: " + angler.tackle().state());
        angler.leave(helper);
        helper.succeed();
    }

    /**
     * A trophy the angler has earned comes before any fish, as Starcatcher's own roll gives it: it snags, lands as the item with no
     * weight on it, is written into the guide (so it comes once) and is no fish caught.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 800)
    public static void starcatcherTrophyComesFirst(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        Item trophy = Anglers.item(Starcatcher.MOD_ID, "trophy_copper");
        ResourceLocation trophyEntry = entry(helper, "trophy_copper");
        check(helper, !CatchRoll.roll(angler.tackle()).get(0).is(trophy), "no trophy before it is earned");
        // Its copper trophy asks 25 catches in all (Starcatcher 3) or ten kinds (Starcatcher 4): a dozen kinds, thrice each.
        StarcatcherBridge.fishEntries(helper.getLevel()).stream().limit(12).forEach(kind -> StarcatcherBridge.markCaught(player, kind, 3));
        // What else those catches earned (a message in a bottle, a hook of its quests) comes in its turn, each once.
        List<ItemStack> rolled = CatchRoll.roll(angler.tackle());
        for (int i = 0; i < 20 && !rolled.get(0).is(trophy) && !rolled.get(0).is(ItemTags.FISHES); i++) {
            Starcatcher.landed(player, angler.rod(), rolled.get(0), angler.tackle().position(), 20, false, true);
            rolled = CatchRoll.roll(angler.tackle());
        }
        check(helper, rolled.size() == 1 && rolled.get(0).is(trophy), "the trophy earned comes before any fish: " + rolled);
        angler.tackle().onLine().somethingComes(rolled);
        check(helper, angler.tackle().state() == TackleState.SNAG, "it snags the hook: " + angler.tackle().state());
        angler.tackle().onLine().hook(rolled, angler.rod());
        reelIn(helper, angler);
        helper.succeedWhen(() -> {
            helper.assertTrue(angler.tackle().isRemoved(), "still fishing: " + angler.tackle().state());
            ItemStack landed = find(player, trophy);
            check(helper, !landed.isEmpty() && Catches.weight(landed) < 0.0D && !landed.hasTag(), "the trophy lands as it is: " + landed.getTag());
            check(helper, StarcatcherBridge.entryCaught(player, trophyEntry), "and is in Starcatcher's guide");
            check(helper, player.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT)) == 0, "a trophy is no fish caught");
            TackleEntity again = TackleEntity.placed(player, angler.rod(), helper.absoluteVec(new Vec3(5.5D, 1.85D, 5.5D)), TackleState.WAIT);
            check(helper, !CatchRoll.roll(again).get(0).is(trophy), "it comes once");
            again.discard();
            angler.leave(helper);
        });
    }

    /**
     * A hook its quests give comes to our rod too: its amethyst hook, once the message that tells of it was read (in Starcatcher 6 the
     * quest asks for that very message, which only the angler knows, not the hook in the water).
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void starcatcherQuestHookComes(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        Item hook = Anglers.item(Starcatcher.MOD_ID, "amethyst_hook");
        StarcatcherBridge.fishEntries(helper.getLevel()).forEach(kind -> StarcatcherBridge.markCaught(player, kind, 1));
        StarcatcherBridge.entries(helper.getLevel()).stream().filter(id -> id.getPath().equals("message/amethyst_hook"))
                .forEach(id -> StarcatcherBridge.markCaught(player, id, 1));
        boolean came = false;
        // What else all those catches earned comes in its turn, each once.
        for (int i = 0; i < 100 && !came; i++) {
            ItemStack rolled = CatchRoll.roll(angler.tackle()).get(0);
            came = rolled.is(hook);
            Starcatcher.landed(player, angler.rod(), rolled, angler.tackle().position(), 20, false, true);
        }
        check(helper, came, "its amethyst hook comes up to an angler who read of it");
        StarcatcherTests.nothingFailed(helper);
        angler.leave(helper);
        helper.succeed();
    }

    /**
     * A message another player threw into the sea comes to our hook now and then, snags, and once landed is out of the sea. In a
     * batch of its own: a message in the sea comes to every angler's hook, the other tests' too.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40, batch = "starcatcherBottle")
    public static void starcatcherBottleComes(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        Item bottle = Anglers.item(Starcatcher.MOD_ID, "message_in_a_bottle");
        StarcatcherBridge.clearMessages(helper.getLevel());
        StarcatcherBridge.throwMessage(helper.getLevel(), player.getUUID(), "my own");
        for (int i = 0; i < 300; i++) {
            ItemStack rolled = CatchRoll.roll(angler.tackle()).get(0);
            check(helper, !StarcatcherBridge.messageText(rolled).equals("my own"), "an angler never fishes up their own message");
        }
        StarcatcherBridge.throwMessage(helper.getLevel(), UUID.randomUUID(), "from afar");
        ItemStack caught = ItemStack.EMPTY;
        for (int i = 0; i < 600 && caught.isEmpty(); i++) {
            List<ItemStack> rolled = CatchRoll.roll(angler.tackle());
            if (rolled.get(0).is(bottle) && StarcatcherBridge.messageText(rolled.get(0)).equals("from afar")) {
                caught = rolled.get(0);
            }
        }
        check(helper, !caught.isEmpty(), "another player's message comes now and then");
        angler.tackle().onLine().somethingComes(List.of(caught));
        check(helper, angler.tackle().state() == TackleState.SNAG, "a bottle snags the hook: " + angler.tackle().state());
        LandedCatch landed = Starcatcher.landed(player, angler.rod(), caught, angler.tackle().position(), 20, false, true);
        check(helper, !landed.counted() && !landed.gone() && landed.instead() == null, "it lands as the bottle");
        check(helper, StarcatcherBridge.messagesAtSea(helper.getLevel()) == 1, "landed, it is out of the sea");
        StarcatcherBridge.clearMessages(helper.getLevel());
        angler.leave(helper);
        helper.succeed();
    }

    /**
     * An empty bucket goes on our bait slot; no fish comes sooner for it, and a fish of Starcatcher's landed with it on the hook goes
     * into its bucket alive, weight and all, for one bucket of the rod.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 1600)
    public static void bucketBringsTheFishAlive(GameTestHelper helper) {
        Item minnow = Anglers.item(Starcatcher.MOD_ID, "crystalback_minnow");
        Item bucket = Anglers.item(Starcatcher.MOD_ID, "starcaught_bucket");
        ItemStack buckets = new ItemStack(Items.BUCKET, 2);
        check(helper, Tackle.fits(RodTackle.BAIT, buckets) && Tackle.baitLure(buckets) == 0, "a bucket goes on the hook and lures no fish");
        Anglers.pour(helper);
        Anglers.deepen(helper);
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        // In survival: nothing on the rod is used up in creative.
        player.setGameMode(GameType.SURVIVAL);
        // On the rod before the cast: a rod changed in the hand ends its cast.
        ItemStack rod = Anglers.rod(RodMaterial.NEPTUNIUM, true, true);
        RodTackle.slots(rod).setStackInSlot(RodTackle.BAIT, buckets);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        Anglers.Out angler = new Anglers.Out(player,
                TackleEntity.placed(player, rod, helper.absoluteVec(new Vec3(5.5D, 1.85D, 5.5D)), TackleState.WAIT));
        check(helper, !angler.tackle().baited(), "a bucket is no bait to the wait");
        helper.runAfterDelay(5, () -> {
            angler.tackle().onLine().trusting();
            angler.tackle().onLine().somethingComes(List.of(new ItemStack(minnow)));
            angler.tackle().onLine().hook(List.of(new ItemStack(minnow)), angler.rod());
        });
        reelIn(helper, angler);
        helper.succeedWhen(() -> {
            helper.assertTrue(angler.tackle().isRemoved(), "still fishing: " + angler.tackle().state());
            ItemStack landed = find(player, bucket);
            check(helper, !landed.isEmpty() && find(player, minnow).isEmpty(), "the minnow comes home in Starcatcher's bucket");
            ItemStack inside = StarcatcherBridge.bucketedFish(landed);
            check(helper, inside.is(minnow) && Catches.weight(inside) > 0.0D && StarcatcherBridge.gramsOn(inside) > 0.0D,
                    "the very fish, with its weight: " + inside);
            check(helper, RodTackle.bait(angler.rod()).is(Items.BUCKET) && RodTackle.bait(angler.rod()).getCount() == 1,
                    "one bucket left on the rod: " + RodTackle.bait(angler.rod()));
            check(helper, StarcatcherBridge.inGuide(player, minnow), "and the catch is in the guide");
            angler.leave(helper);
        });
    }

    /** A fish landed on our rod scores in a tournament of Starcatcher's the angler is in; a trophy does not. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void tournamentCountsOurCatch(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        Object tournament = StarcatcherBridge.startTournament(player);
        Vec3 at = angler.tackle().position();
        Starcatcher.landed(player, angler.rod(), new ItemStack(Anglers.item(Starcatcher.MOD_ID, "trophy_copper")), at, 20, false, true);
        LandedCatch landed = Starcatcher.landed(player, angler.rod(), new ItemStack(Anglers.item(Starcatcher.MOD_ID, "crystalback_minnow")),
                at, 20, false, true);
        float score = StarcatcherBridge.endTournament(tournament, player);
        check(helper, landed.counted(), "Starcatcher counts the minnow as a fish caught");
        // Every rank is worth ten points in the test's tournament.
        check(helper, Math.abs(score - 10.0F) < 0.01F, "the fish scores, the trophy does not: " + score);
        StarcatcherTests.nothingFailed(helper);
        angler.leave(helper);
        helper.succeed();
    }

    /**
     * What Starcatcher's modifiers on a hat say is done on our rod: ranks kept away, a tired fish and more experience; how a fish gets
     * away and how fast the reel turns; one more fish, no golden catch and a catch that does not show itself. They are written on the
     * hats here, for which hat has which changes with Starcatcher's version; its lime one is read as it is.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 1600)
    public static void hatsWorkOnOurRod(GameTestHelper helper) {
        Item minnow = Anglers.item(Starcatcher.MOD_ID, "crystalback_minnow");
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        CatchEffects bare = Starcatcher.effects(player, angler.rod());
        check(helper, bare.extraFish(true) == 0 && !bare.noGolden() && bare.hidden() == 0.0F && bare.stamina() == 1.0F
                && bare.waitScale() == 1.0F && bare.cast() == 1.0F && bare.reel() == 1.0F && bare.slack() == 1.0F
                && bare.tearing() == 1.0F && !bare.neverLost(), "bare-headed nothing changes: " + bare);
        check(helper, !bare.golden().isEmpty(), "a golden catch has Starcatcher's own chance on our rod: " + bare.golden());
        player.setItemSlot(EquipmentSlot.HEAD, StarcatcherBridge.withModifiers(Items.LEATHER_HELMET,
                "{type:'starcatcher:adjust_hp',multiplier:0.5}", "{type:'starcatcher:extra_exp_based_on_performance'}",
                "{type:'starcatcher:restricted_rarities',rarities:['epic','legendary']}"));
        CatchEffects green = Starcatcher.effects(player, angler.rod());
        check(helper, !green.takes("epic") && !green.takes("legendary") && green.takes("common") && green.stamina() == 0.5F
                && green.extraExperience(), "ranks kept away, a tired fish, more experience: " + green);
        player.setItemSlot(EquipmentSlot.HEAD, StarcatcherBridge.withModifiers(Items.LEATHER_HELMET,
                "{type:'starcatcher:adjust_decay_rate',multiplier:0.6}"));
        check(helper, Starcatcher.effects(player, angler.rod()).slack() < 1.0F, "a slower escape keeps a fish on a slack line longer");
        player.setItemSlot(EquipmentSlot.HEAD, StarcatcherBridge.withModifiers(Items.LEATHER_HELMET,
                "{type:'starcatcher:adjust_handle_speed',multiplier:1.25}"));
        check(helper, Starcatcher.effects(player, angler.rod()).reel() > 1.0F, "a faster handle turns the reel faster");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Anglers.item(Starcatcher.MOD_ID, "fisherman_hat_lime")));
        check(helper, Starcatcher.effects(player, angler.rod()).waitScale() == 0.5F, "its lime hat halves the wait");
        player.setItemSlot(EquipmentSlot.HEAD, StarcatcherBridge.withModifiers(Items.LEATHER_HELMET,
                "{type:'starcatcher:extra_base_catch',count:1,only_for_perfect_catch:false}", "{type:'starcatcher:cancel_golden'}",
                "{type:'starcatcher:hide_catch',weight:1.0}"));
        CatchEffects gray = Starcatcher.effects(player, angler.rod());
        check(helper, gray.extraFish(false) == 1 && gray.noGolden() && gray.hidden() == 1.0F, "one more fish, none golden, none shown: " + gray);
        Item unknown = Anglers.item(Starcatcher.MOD_ID, "unknown_fish");
        helper.runAfterDelay(5, () -> {
            TackleEntity tackle = angler.tackle();
            tackle.onLine().trusting();
            tackle.onLine().somethingComes(List.of(new ItemStack(minnow)));
            check(helper, tackle.onLine().liveFish() == null && tackle.state() == TackleState.NIBBLE,
                    "the catch bites unseen: " + tackle.state());
            tackle.onLine().hook(List.of(new ItemStack(minnow)), angler.rod());
            check(helper, tackle.caught().is(unknown), "and is an unknown fish on the line: " + tackle.caught());
        });
        boolean[] shown = {false};
        helper.onEachTick(() -> {
            TackleEntity tackle = angler.tackle();
            if (!tackle.isRemoved() && tackle.state() == TackleState.LIFT && tackle.caught().is(minnow)) {
                shown[0] = true;
            }
        });
        reelIn(helper, angler);
        helper.succeedWhen(() -> {
            helper.assertTrue(angler.tackle().isRemoved(), "still fishing: " + angler.tackle().state());
            check(helper, shown[0], "lifted out, it shows itself");
            int minnows = 0;
            int weighed = 0;
            for (ItemStack stack : player.getInventory().items) {
                if (stack.is(minnow)) {
                    minnows += stack.getCount();
                    weighed += Catches.weight(stack) > 0.0D ? stack.getCount() : 0;
                }
            }
            check(helper, minnows == 2 && weighed == 1, "one more minnow comes with the one fought: " + minnows);
            angler.leave(helper);
        });
    }

    /**
     * Starcatcher's cloud bobber is a float that hangs in the air: hung there it stays up, nothing of the water comes to it (and
     * nothing at all where no fish of the air lives), and a fish of the air is bitten unseen, fought and landed as on water.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 1600)
    public static void cloudFloatFishesTheAir(GameTestHelper helper) {
        Item cloudfin = Anglers.item(Starcatcher.MOD_ID, "chorus_minnow");
        Player player = Anglers.onBank(helper, true);
        ItemStack rod = Anglers.rod(RodMaterial.NEPTUNIUM, true, false);
        RodTackle.slots(rod).setStackInSlot(RodTackle.BOBBER, new ItemStack(Anglers.item(Starcatcher.MOD_ID, "cloud_bobber")));
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        check(helper, TackleStats.of(rod).features().contains(TackleTable.AIR), "its cloud bobber hangs in the air");
        // Ten blocks over the pool's far side: nothing under it for more than the drop it asks.
        Vec3 high = helper.absoluteVec(new Vec3(5.5D, 12.0D, 6.5D));
        TackleEntity tackle = TackleEntity.placed(player, rod, high, TackleState.GROUND);
        check(helper, tackle.cloud() && !tackle.aloft(), "a cloud float is on the line");
        tackle.hover();
        Anglers.Out angler = new Anglers.Out(player, tackle);
        helper.runAfterDelay(40, () -> {
            check(helper, tackle.aloft() && tackle.state() == TackleState.WAIT && Math.abs(tackle.getY() - high.y) < 0.05D,
                    "hung, it stays up and waits: " + tackle.state() + " at " + tackle.getY());
            for (int i = 0; i < 200; i++) {
                List<ItemStack> rolled = CatchRoll.roll(tackle);
                // A message in a bottle of Starcatcher's own may: it comes anywhere, once.
                check(helper, rolled.isEmpty() || rolled.get(0).is(Anglers.item(Starcatcher.MOD_ID, "message_in_a_bottle")),
                        "nothing of the water comes to a float in the air: " + rolled);
            }
            tackle.onLine().trusting();
            tackle.onLine().somethingComes(List.of(new ItemStack(cloudfin)));
            check(helper, tackle.onLine().liveFish() == null && tackle.state() == TackleState.NIBBLE,
                    "a fish of the air bites unseen: " + tackle.state());
            tackle.onLine().hook(List.of(new ItemStack(cloudfin)), rod);
        });
        reelIn(helper, angler);
        helper.succeedWhen(() -> {
            helper.assertTrue(tackle.isRemoved(), "still fishing: " + tackle.state());
            ItemStack landed = find((ServerPlayer) player, cloudfin);
            check(helper, !landed.isEmpty() && Catches.weight(landed) > 0.0D, "the fish of the air is landed, weighed: " + landed);
            angler.leave(helper);
        });
    }

    /**
     * Starcatcher's creeper, which its gunpowder bait calls up: it comes to our hook as a snag and, landed, walks out of the water
     * as the creature, no item, written into the guide. The same head from anywhere else is only a head.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void starcatcherCreeperComesOut(GameTestHelper helper) {
        Anglers.pour(helper);
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        RodTackle.slots(rod).setStackInSlot(RodTackle.BAIT, new ItemStack(Anglers.item(Starcatcher.MOD_ID, "gunpowder_bait"), 8));
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        Anglers.Out angler = new Anglers.Out(player,
                TackleEntity.placed(player, rod, helper.absoluteVec(new Vec3(5.5D, 1.85D, 5.5D)), TackleState.WAIT));
        ItemStack head = ItemStack.EMPTY;
        Map<String, Integer> kinds = new TreeMap<>();
        for (int i = 0; i < 2000 && head.isEmpty(); i++) {
            List<ItemStack> rolled = CatchRoll.roll(angler.tackle());
            kinds.merge(rolled.get(0).toString(), 1, Integer::sum);
            if (rolled.get(0).is(Anglers.item(Starcatcher.MOD_ID, "message_in_a_bottle"))) {
                // Starcatcher 6 tells of the creeper in a message first, called up by the same bait: landed, it comes once.
                Starcatcher.landed(player, rod, rolled.get(0), angler.tackle().position(), 20, false, true);
            }
            if (rolled.get(0).is(Items.CREEPER_HEAD)) {
                head = rolled.get(0);
            }
        }
        check(helper, !head.isEmpty(), "its gunpowder bait calls the creeper up: " + kinds);
        angler.tackle().onLine().somethingComes(List.of(head));
        check(helper, angler.tackle().state() == TackleState.SNAG, "it snags the hook: " + angler.tackle().state());
        Vec3 at = angler.tackle().position();
        LandedCatch plain = Starcatcher.landed(player, rod, new ItemStack(Items.CREEPER_HEAD), at, 20, false, true);
        check(helper, !plain.gone(), "a head from elsewhere is only a head");
        LandedCatch landed = Starcatcher.landed(player, rod, head, at, 20, false, true);
        List<Creeper> creepers = helper.getLevel().getEntitiesOfClass(Creeper.class, new AABB(at, at).inflate(2.0D));
        check(helper, landed.gone() && creepers.size() == 1, "landed, it is the creeper and no item: " + creepers.size());
        creepers.forEach(Creeper::discard);
        angler.leave(helper);
        helper.succeed();
    }

    /**
     * Starcatcher's potion of the angler's might works on our rod as its tooltip says: a fish is easier to reel in and a golden catch
     * is likelier.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void potionWorksOnOurRod(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        int chances = Starcatcher.effects(player, angler.rod()).golden().size();
        MobEffect might = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse(Starcatcher.MOD_ID + ":anglers_might"));
        check(helper, might != null, "its potion of the angler's might is there");
        player.addEffect(new MobEffectInstance(might, 200, 0));
        CatchEffects drunk = Starcatcher.effects(player, angler.rod());
        check(helper, drunk.stamina() == 0.75F && drunk.golden().size() == chances + 1, "its potion of the angler's might: " + drunk);
        player.removeAllEffects();
        angler.leave(helper);
        helper.succeed();
    }

    /**
     * Its fish of the day comes on our rod as often as in its own pool: its place taken five times. The kind is one of the spot's
     * fish, made the fish of the day for the test only.
     */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void fishOfTheDayComesMoreOften(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false);
        ServerLevel level = helper.getLevel();
        ResourceLocation before = StarcatcherBridge.makeFishOfTheDay(level, Items.AIR);
        int picks = 4000;
        Map<Item, Integer> plain = picks(angler, picks);
        Item kind = null;
        for (Map.Entry<Item, Integer> entry : plain.entrySet()) {
            double share = entry.getValue() / (double) picks;
            if (share > 0.03D && share < 0.3D && (kind == null || entry.getValue() > plain.get(kind))) {
                kind = entry.getKey();
            }
        }
        check(helper, kind != null, "a fish of the spot to make the fish of the day: " + plain);
        StarcatcherBridge.makeFishOfTheDay(level, kind);
        Map<Item, Integer> day = picks(angler, picks);
        StarcatcherBridge.restoreFishOfTheDay(level, before);
        double share = plain.get(kind) / (double) picks;
        double expected = 5.0D * share / (1.0D + 4.0D * share);
        double got = day.getOrDefault(kind, 0) / (double) picks;
        check(helper, Math.abs(got - expected) < 0.06D, "the fish of the day comes five times as often: " + share + " -> " + got
                + ", expected " + expected);
        angler.leave(helper);
        helper.succeed();
    }

    /** How often each of Starcatcher's fish of the spot comes in {@code picks} picks from a fresh pool for the angler's float. */
    private static Map<Item, Integer> picks(Anglers.Out angler, int picks) {
        CatchPool pool = Starcatcher.pool(angler.tackle(), angler.player(), angler.rod(), ItemStack.EMPTY,
                kind -> new ItemStack(kind).is(ItemTags.FISHES));
        Map<Item, Integer> counts = new HashMap<>();
        for (int i = 0; i < picks; i++) {
            counts.merge(pool.pick(angler.player().getRandom()).getItem(), 1, Integer::sum);
        }
        return counts;
    }

    /** Holds the reel while a catch is on and the drag does not slip, every tick. */
    private static void reelIn(GameTestHelper helper, Anglers.Out angler) {
        helper.onEachTick(() -> {
            TackleEntity tackle = angler.tackle();
            if (!tackle.isRemoved() && tackle.state().fighting() && tackle.state() != TackleState.LIFT
                    && tackle.onLine().fight() != null && !tackle.onLine().fight().locked()) {
                angler.reel();
            }
        });
    }

    private static ItemStack find(ServerPlayer player, Item kind) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(kind)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** The id of the entry of Starcatcher's fish registry with this path. */
    private static ResourceLocation entry(GameTestHelper helper, String path) {
        return StarcatcherBridge.entries(helper.getLevel()).stream().filter(id -> id.getPath().equals(path)).findFirst().orElseThrow();
    }

    /** Every template Starcatcher has dresses our rod: a look, a point of its stat, the blank and the parts as they were. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", timeoutTicks = 20)
    public static void templatesDressOurRod(GameTestHelper helper) {
        int templates = 0;
        for (Item item : ForgeRegistries.ITEMS.getValues()) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
            if (Starcatcher.MOD_ID.equals(id.getNamespace()) && id.getPath().endsWith("_smithing_template")) {
                templates++;
                check(helper, RodSkins.of(new ItemStack(item)) != null, "no skin for " + id);
            }
        }
        check(helper, templates == RodSkins.names().size(), templates + " templates, " + RodSkins.names().size() + " skins");
        ItemStack rod = Anglers.rod(RodMaterial.IRON, true, true);
        TackleStats bare = TackleStats.of(rod);
        for (String skin : RodSkins.names()) {
            ItemStack template = RodSkins.template(skin);
            check(helper, skin.equals(RodSkins.of(template)), "the template of " + skin + ": " + template);
            TackleStats then = TackleStats.withPart(rod, template);
            check(helper, then != null, "the panel shows what " + skin + " changes");
            ItemStack old = RodSkins.template(RodData.skin(rod));
            template.setCount(2);
            ItemStack back = RodSkins.dress(rod, template);
            check(helper, back != null && ItemStack.isSameItem(back, old) && template.getCount() == 1,
                    skin + " takes one template and gives " + old + " back, not " + back);
            check(helper, RodSkins.dress(rod, template) == null && template.getCount() == 1, "the same skin again takes nothing");
            RodParts parts = RodParts.of(rod);
            check(helper, parts != null && skin.equals(parts.skin()) && parts.material() == RodMaterial.IRON && parts.line(),
                    "the look follows: " + parts);
            TackleStats stats = TackleStats.of(rod);
            RodSkins.part(skin).points().forEach((stat, points) ->
                    check(helper, stats.get(stat) == bare.get(stat) + points && stats.get(stat) == then.get(stat), skin + " gives " + stat));
            check(helper, stats.strength() == bare.strength(), skin + " makes no rod stronger");
        }
        check(helper, BlankMaterials.install(rod, new ItemStack(Items.DIAMOND, 3)) && RodData.skin(rod) != null,
                "a new blank keeps its skin");
        helper.succeed();
    }

    /** The templates Starcatcher keeps on its minigame's treasure bar come up with their fish: now and then, always with a perfect one. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "pool", timeoutTicks = 40)
    public static void templateComesWithItsFish(GameTestHelper helper) {
        ServerPlayer player = (ServerPlayer) Anglers.onBank(helper, true);
        ItemStack fish = new ItemStack(Anglers.item(Starcatcher.MOD_ID, "willish"));
        check(helper, "kimbe".equals(RodSkins.of(Starcatcher.template(player, fish, true))), "a perfect willish brings its template");
        int came = 0;
        for (int i = 0; i < 400; i++) {
            came += Starcatcher.template(player, fish, false).isEmpty() ? 0 : 1;
        }
        check(helper, came > 50 && came < 160, "about one willish in four brings it: " + came + " of 400");
        check(helper, Starcatcher.template(player, new ItemStack(Items.COD), true).isEmpty(), "a cod guards none");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
