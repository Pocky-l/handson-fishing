package com.pockyl.handson_fishing.gametest;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.StardewFishing;
import com.pockyl.handson_fishing.compat.Tide;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.Catch;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.LeavingFish;
import com.pockyl.handson_fishing.tackle.LiveFish;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;
import com.pockyl.handson_fishing.tackle.WaterSurface;

import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;
import static com.pockyl.handson_fishing.gametest.FightTests.id;

/**
 * Real fish at the hook: one comes from out in the water when the lake has none, a fish of the lake is taken first and is the
 * catch, a fish let go gets its own mind back, the hook snags junk, the reel turns only while use is held, a bare hook baits
 * itself from the off hand, and the wait is three times as long without bait.
 */
@GameTestHolder(HandsOnFishing.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LiveFishTests {
    private LiveFishTests() {
    }

    private static Anglers.Out angler(GameTestHelper helper, RodMaterial material, boolean reel) {
        return Anglers.out(helper, material, reel, false);
    }

    /**
     * The real way a held button comes to the server: the game repeats the use every 4 ticks through the player's game mode, and
     * the line keeps coming in between them.
     */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void serverHeldUse(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, true);
        net.minecraft.server.level.ServerPlayer player = (net.minecraft.server.level.ServerPlayer) angler.player();
        TackleEntity tackle = angler.tackle();
        int[] tick = {0};
        double[] from = {0.0D};
        helper.onEachTick(() -> {
            tick[0]++;
            double distance = tackle.position().subtract(player.position()).horizontalDistance();
            if (tick[0] == 5) {
                from[0] = distance;
            }
            if (tick[0] >= 5 && tick[0] < 20 && (tick[0] - 5) % 4 == 0) {
                player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
            }
            if (tick[0] == 20) {
                check(helper, !tackle.isRemoved() && distance < from[0] - 1.2D, "the line keeps coming in: " + from[0] + " -> " + distance);
                angler.leave(helper);
                helper.succeed();
            }
        });
    }

    /**
     * A held use while the line is out never makes the server send the angler's whole inventory anew (vanilla does so after a use
     * of an item with a use duration that does not start using): the client's rod would be a new stack at every repeat, drawn a
     * few frames uncast in first person. The line still comes in.
     */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void heldUseKeepsInventory(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, true);
        ServerPlayer player = (ServerPlayer) angler.player();
        EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
        TackleEntity tackle = angler.tackle();
        int[] tick = {0};
        int[] resent = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 5) {
                channel.outboundMessages().clear();
            }
            if (tick[0] >= 5 && tick[0] < 20 && (tick[0] - 5) % 4 == 0) {
                player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
            }
            if (tick[0] > 5) {
                for (Object sent; (sent = channel.readOutbound()) != null; ) {
                    if (sent instanceof ClientboundContainerSetContentPacket) {
                        resent[0]++;
                    }
                }
            }
            if (tick[0] == 20) {
                check(helper, resent[0] == 0, "the inventory was sent anew " + resent[0] + " times");
                check(helper, !tackle.isRemoved() && tackle.reeling(), "the held use still reels");
                angler.leave(helper);
                helper.succeed();
            }
        });
    }

    /** With no fish in the pool, a cod comes in from the water, led by the tackle, swims to the hook and tries the bait there. */
    @GameTest(template = "pool", timeoutTicks = 400)
    public static void fishSwimsToHook(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.WOODEN, true, false, true);
        TackleEntity tackle = angler.tackle();
        tackle.onLine().trusting();
        int[] tick = {0};
        boolean[] seen = {false};
        net.minecraft.world.entity.Entity[] led = {null};
        String[] lost = {""};
        String[] spawned = {""};
        helper.onEachTick(() -> {
            tick[0]++;
            if (led[0] != null && lost[0].isEmpty() && tackle.onLine().liveFish() == null && !seen[0]) {
                lost[0] = "let go at tick " + tick[0] + " at " + led[0].position() + ", alive " + led[0].isAlive() + ", removed "
                        + led[0].getRemovalReason() + ", float in water " + tackle.onWater();
            }
            if (tick[0] == 5) {
                // The lake's own fish (they come to the water near the players of the other tests) would be led in its place.
                helper.getLevel().getEntitiesOfClass(AbstractFish.class, AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(0, -1, 0)),
                        helper.absolutePos(new BlockPos(11, 3, 11)))).forEach(net.minecraft.world.entity.Entity::discard);
                tackle.onLine().somethingComes(List.of(new ItemStack(Items.COD)));
                LiveFish fish = tackle.onLine().liveFish();
                led[0] = fish == null ? null : fish.entity();
                spawned[0] = fish == null ? "none" : helper.relativeVec(fish.position()).toString();
                check(helper, fish != null && fish.entity() instanceof Cod && fish.entity().isNoAi(),
                        "a cod comes, led by the tackle: " + (fish == null ? null : fish.entity()));
                check(helper, fish.position().distanceTo(tackle.hookPoint()) > 1.5D, "it comes from out in the water");
                check(helper, tackle.fish() == fish.entity(), "the client is told which fish it is");
            } else if (tick[0] == 380 && !seen[0]) {
                LiveFish fish = tackle.onLine().liveFish();
                helper.fail("no nibble: came from " + spawned[0] + ", phase " + tackle.state() + ", hook " + tackle.hookPoint() + ", float "
                        + tackle.position()
                        + ", fish " + (fish == null ? "gone: " + lost[0] : fish.position() + " mouth " + LiveFish.mouth(fish.entity(), 1.0F)));
            } else if (tick[0] > 5 && !seen[0] && tackle.state() == TackleState.NIBBLE) {
                seen[0] = true;
                LiveFish fish = tackle.onLine().liveFish();
                double reach = LiveFish.mouth(fish.entity(), 1.0F).distanceTo(tackle.hookPoint());
                check(helper, reach < 1.0D, "the fish is at the hook when it nibbles: " + reach);
                angler.leave(helper);
                check(helper, LiveFish.summoned(fish.entity()) && fish.alive(), "the cast gone, the fish that swam in swims off");
                fish.entity().discard();
                helper.succeed();
            }
        });
    }

    /**
     * A fish that swam in for the bait leaves with the line: reeled in empty before it is hooked, it swims off, cannot be hurt, and
     * is gone within four seconds; a fish of the lake that came stays in its lake with its own mind back.
     */
    @GameTest(template = "pool", timeoutTicks = 140)
    public static void summonedFishLeavesWithLine(GameTestHelper helper) {
        Anglers.Out summoner = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false, true);
        LiveFish[] came = {null};
        helper.runAfterDelay(5, () -> {
            summoner.tackle().onLine().somethingComes(List.of(new ItemStack(Items.SALMON)));
            came[0] = summoner.tackle().onLine().liveFish();
            check(helper, came[0] != null && LiveFish.summoned(came[0].entity()), "a salmon swam in");
            summoner.tackle().retrieve();
            check(helper, came[0].alive() && !came[0].entity().hurt(helper.getLevel().damageSources().playerAttack(summoner.player()), 100.0F),
                    "leaving, it cannot be hurt");
        });
        helper.runAfterDelay(5 + LeavingFish.MOST_TICKS + 5, () -> {
            check(helper, came[0].entity().isRemoved(), "four seconds later the salmon is gone");
            helper.succeed();
        });
    }

    /** A fish of the lake that came to the bait is not taken away with the line: it swims on in its lake. */
    @GameTest(template = "pool", timeoutTicks = 140)
    public static void lakeFishStaysWhenLineGoes(GameTestHelper helper) {
        Anglers.Out angler = Anglers.out(helper, RodMaterial.NEPTUNIUM, true, false, true);
        Cod cod = EntityType.COD.create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(2.5D, 1.2D, 7.5D));
        cod.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        // A wild fish despawns at once with the nearest player (of another test) over 128 blocks away.
        cod.setPersistenceRequired();
        helper.getLevel().addFreshEntity(cod);
        helper.runAfterDelay(5, () -> {
            angler.tackle().onLine().somethingComes(List.of(new ItemStack(Items.COD)));
            LiveFish came = angler.tackle().onLine().liveFish();
            check(helper, came != null && came.entity() == cod && !LiveFish.summoned(cod), "the lake's cod came");
            angler.tackle().retrieve();
        });
        helper.runAfterDelay(5 + LeavingFish.MOST_TICKS + 5, () -> {
            check(helper, cod.isAlive() && !cod.isRemoved() && !cod.isNoAi(), "the lake's cod swims on");
            cod.discard();
            helper.succeed();
        });
    }

    /** A cod already in the pool comes only for a rolled cod; for another kind it is passed over and that kind swims in. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void lakeFishComes(GameTestHelper helper) {
        Anglers.Out angler = angler(helper, RodMaterial.WOODEN, true);
        TackleEntity tackle = angler.tackle();
        Cod cod = EntityType.COD.create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(2.5D, 1.2D, 7.5D));
        cod.moveTo(at.x, at.y, at.z);
        // A wild fish despawns at once with the nearest player (of another test) over 128 blocks away.
        cod.setPersistenceRequired();
        helper.getLevel().addFreshEntity(cod);
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (++tick[0] != 5) {
                return;
            }
            tackle.onLine().somethingComes(List.of(new ItemStack(Items.SALMON)));
            LiveFish other = tackle.onLine().liveFish();
            check(helper, other == null || other.entity() != cod && other.item().is(Items.SALMON),
                    "a salmon rolled: the lake's cod does not take its place: " + (other == null ? null : other.entity()));
            angler.leave(helper);
            if (other != null) {
                other.entity().discard();
            }
            Anglers.Out again = angler(helper, RodMaterial.WOODEN, true);
            again.tackle().onLine().somethingComes(List.of(new ItemStack(Items.COD)));
            LiveFish fish = again.tackle().onLine().liveFish();
            check(helper, fish != null && fish.entity() == cod, "a cod rolled: the lake's cod comes: " + (fish == null ? null : fish.entity()));
            check(helper, fish.item().is(Items.COD), "and it is what would be caught: " + fish.item());
            again.leave(helper);
            check(helper, !cod.isNoAi(), "let go, it has its own mind back");
            cod.discard();
            helper.succeed();
        });
    }

    /** Most bites go to the fish already near the hook: a salmon rolled, the pool's cod takes it and is what would be caught. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void nearFishTakesTheBite(GameTestHelper helper) {
        Anglers.Out angler = angler(helper, RodMaterial.WOODEN, true);
        Cod cod = EntityType.COD.create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(2.5D, 1.2D, 7.5D));
        cod.moveTo(at.x, at.y, at.z);
        cod.setPersistenceRequired();
        helper.getLevel().addFreshEntity(cod);
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (++tick[0] != 5) {
                return;
            }
            angler.tackle().onLine().somethingComes(List.of(new ItemStack(Items.SALMON)), true);
            LiveFish fish = angler.tackle().onLine().liveFish();
            check(helper, fish != null && fish.entity() == cod, "the nearby cod did not come: " + (fish == null ? null : fish.entity()));
            check(helper, fish.item().is(Items.COD), "and it is what would be caught: " + fish.item());
            angler.leave(helper);
            cod.discard();
            helper.succeed();
        });
    }

    /**
     * A rolled kind that never swims to the hook keeps its bite: the cod near the hook leaves it, and it bites unseen. Cooked cod
     * (a fish by its tag, with no creature of its own) stands for another mod's fish that is no fish entity, as Hybrid Aquatic's.
     */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void unseenKindKeepsItsBite(GameTestHelper helper) {
        Anglers.Out angler = angler(helper, RodMaterial.WOODEN, true);
        Cod cod = EntityType.COD.create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(2.5D, 1.2D, 7.5D));
        cod.moveTo(at.x, at.y, at.z);
        cod.setPersistenceRequired();
        helper.getLevel().addFreshEntity(cod);
        int[] tick = {0};
        helper.onEachTick(() -> {
            if (++tick[0] != 5) {
                return;
            }
            check(helper, !LiveFish.swims(helper.getLevel(), Items.COOKED_COD) && LiveFish.swims(helper.getLevel(), Items.SALMON),
                    "a cooked cod never swims, a salmon does");
            TackleEntity tackle = angler.tackle();
            tackle.onLine().somethingComes(List.of(new ItemStack(Items.COOKED_COD)), true);
            check(helper, tackle.onLine().liveFish() == null && !LiveFish.held(cod), "the nearby cod took the bite of a kind that never swims");
            check(helper, tackle.state() == TackleState.NIBBLE, "it bites unseen: " + tackle.state());
            angler.leave(helper);
            cod.discard();
            helper.succeed();
        });
    }

    /**
     * Junk snags the hook: no fish comes; struck, it comes in as dead weight and, heavy, draws the float down toward the bottom it
     * lies on; left alone, it holds.
     */
    @GameTest(template = "pool", timeoutTicks = 200)
    public static void snagHooksJunk(GameTestHelper helper) {
        Anglers.Out struck = angler(helper, RodMaterial.WOODEN, true);
        Anglers.Out left = angler(helper, RodMaterial.WOODEN, true);
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            if (tick[0] == 5) {
                struck.tackle().onLine().somethingComes(List.of(new ItemStack(Items.LEATHER_BOOTS)));
                left.tackle().onLine().somethingComes(List.of(new ItemStack(Items.LEATHER_BOOTS)));
                check(helper, struck.tackle().state() == TackleState.SNAG && struck.tackle().onLine().liveFish() == null,
                        "the hook snags, no fish comes: " + struck.tackle().state());
            } else if (tick[0] == 10) {
                struck.use();
                TackleEntity tackle = struck.tackle();
                check(helper, tackle.state() == TackleState.FIGHT && tackle.caught().is(Items.LEATHER_BOOTS)
                        && tackle.onLine().fight() != null && tackle.onLine().fight().power() == 0, "struck, the boots are on as dead weight");
            } else if (tick[0] == 110) {
                TackleEntity tackle = struck.tackle();
                double surface = WaterSurface.at(helper.getLevel(), tackle.position().add(0.0D, 0.3D, 0.0D));
                double floor = WaterSurface.floor(helper.getLevel(), new Vec3(tackle.getX(), surface - 0.05D, tackle.getZ()));
                check(helper, tackle.getY() < surface - 0.15D && Math.abs(tackle.getY() - floor - TackleEntity.JUNK_SINK_OVER) < 0.1D,
                        "the boots drew the float down to just over the bottom: " + (tackle.getY() - floor) + " over it, "
                                + (surface - tackle.getY()) + " under the surface");
            } else if (tick[0] == 150) {
                check(helper, left.tackle().state() == TackleState.SNAG && !left.tackle().isRemoved(),
                        "left alone, the snag holds until the line is pulled: " + left.tackle().state());
                struck.leave(helper);
                left.leave(helper);
                helper.succeed();
            }
        });
    }

    /**
     * The catch is rolled from vanilla's table as Aquaculture fills it, and its treasure asks for open water: none in the shallow
     * pool, some once the water under the float is deep and wide (a lucky rod, so treasure is common).
     */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void treasureNeedsOpenWater(GameTestHelper helper) {
        Anglers.pour(helper);
        Player player = Anglers.onBank(helper, false);
        ItemStack rod = Anglers.rod(RodMaterial.WOODEN, true, true);
        rod.enchant(Anglers.enchantment(helper, Enchantments.LUCK_OF_THE_SEA), 50);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        TackleEntity tackle = TackleEntity.placed(player, rod, helper.absoluteVec(new Vec3(5.5D, 1.85D, 5.5D)), TackleState.WAIT);
        int shallow = treasures(tackle);
        // The floor goes for a moment and comes back: a later test placed here must find the pool as it was.
        BlockState floor = helper.getBlockState(new BlockPos(5, 0, 5));
        for (int x = 3; x <= 7; x++) {
            for (int z = 3; z <= 7; z++) {
                helper.setBlock(x, 0, z, Blocks.WATER);
            }
        }
        int open = treasures(tackle);
        for (int x = 3; x <= 7; x++) {
            for (int z = 3; z <= 7; z++) {
                helper.setBlock(x, 0, z, floor);
            }
        }
        tackle.discard();
        // Tide's treasure of the underground, where the pool lies, asks no open water.
        check(helper, shallow == 0 || Tide.loaded(), "no treasure in the shallow pool: " + shallow);
        // Stardew Fishing's table takes vanilla's place and has no treasure: its own comes in chests.
        check(helper, open > 0 != StardewFishing.loaded(), "treasure in open water: " + open);
        helper.succeed();
    }

    /** How many of twenty rolls at {@code tackle} give vanilla's treasure (the rod in it is ours, the retired rods swapped). */
    private static int treasures(TackleEntity tackle) {
        int found = 0;
        for (int i = 0; i < 20; i++) {
            List<ItemStack> rolled = CatchRoll.roll(tackle);
            ItemStack first = rolled.isEmpty() ? ItemStack.EMPTY : rolled.get(0);
            if (first.is(Items.BOW) || first.is(Items.ENCHANTED_BOOK) || first.is(Items.NAME_TAG) || first.is(Items.NAUTILUS_SHELL)
                    || first.is(Items.SADDLE) || first.is(Items.FISHING_ROD) || first.getItem() instanceof RodItem) {
                found++;
            }
        }
        return found;
    }

    /** The reel turns while use is held and stops within a tick or two of letting go. */
    @GameTest(template = "pool", timeoutTicks = 100)
    public static void heldUseReels(GameTestHelper helper) {
        Anglers.Out angler = angler(helper, RodMaterial.NEPTUNIUM, true);
        int[] tick = {0};
        helper.onEachTick(() -> {
            tick[0]++;
            TackleEntity tackle = angler.tackle();
            if (tick[0] == 5) {
                tackle.onLine().hook(List.of(new ItemStack(Items.COD)), angler.rod());
            } else if (tick[0] > 5 && tick[0] <= 15) {
                angler.reel();
            } else if (tick[0] == 16) {
                check(helper, tackle.reeling(), "held, the reel turns");
            } else if (tick[0] == 23) {
                check(helper, !tackle.reeling() && !tackle.isRemoved(), "let go, it stops");
                angler.leave(helper);
                helper.succeed();
            }
        });
    }

    /** A cast baits a bare hook from the off hand, one bait; a rod with no hook takes none. */
    @GameTest(template = "pool", timeoutTicks = 40)
    public static void baitFromOffhand(GameTestHelper helper) {
        Anglers.Out angler = angler(helper, RodMaterial.WOODEN, true);
        angler.tackle().discard();
        ItemStack rod = angler.rod();
        ItemStack worms = new ItemStack(Items.SPIDER_EYE, 3);
        angler.player().setItemInHand(InteractionHand.OFF_HAND, worms);
        check(helper, !RodItem.baitFromOffhand(angler.player(), rod), "no hook, no bait");
        RodTackle.slots(rod).setStackInSlot(RodSlots.HOOK,
                new ItemStack(FishingItems.IRON_HOOK.get()));
        check(helper, RodItem.baitFromOffhand(angler.player(), rod), "a hook takes the bait");
        check(helper, RodTackle.bait(rod).is(worms.getItem()), "the worm is on the hook");
        check(helper, angler.player().getOffhandItem().getCount() == 2, "one worm from the hand: " + angler.player().getOffhandItem());
        check(helper, !RodItem.baitFromOffhand(angler.player(), rod), "never over a bait already on");
        angler.leave(helper);
        helper.succeed();
    }

    /** The wait for a fish: vanilla's 5 to 30 seconds with bait, three times as long without. */
    @GameTest(template = "pool", timeoutTicks = 20)
    public static void unbaitedWaitsLonger(GameTestHelper helper) {
        RandomSource random = helper.getLevel().getRandom();
        long baited = 0;
        long bare = 0;
        for (int i = 0; i < 400; i++) {
            int withBait = Catch.lureWait(0, true, random);
            int without = Catch.lureWait(0, false, random);
            check(helper, withBait >= 50 && withBait <= 300, "with bait: " + withBait);
            check(helper, without >= 150 && without <= 900 && without % Catch.UNBAITED_WAIT == 0, "without: " + without);
            baited += withBait;
            bare += without;
        }
        double ratio = (double) bare / baited;
        check(helper, ratio > 2.6D && ratio < 3.4D, "about three times as long: " + ratio);
        helper.succeed();
    }

    /** In a one-block pool a bite is unseen but waits as long as a fish would swim: the first call only starts that wait. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", batch = "tiny_pool", timeoutTicks = 20)
    public static void tinyPoolBitesNoSooner(GameTestHelper helper) {
        BlockPos hole = new BlockPos(1, 1, 1);
        for (BlockPos side : BlockPos.betweenClosed(0, 0, 0, 2, 1, 2)) {
            helper.setBlock(side, net.minecraft.world.level.block.Blocks.STONE);
        }
        helper.setBlock(hole, net.minecraft.world.level.block.Blocks.WATER);
        Vec3 float0 = helper.absoluteVec(new Vec3(1.5D, 1.9D, 1.5D));
        check(helper, LiveFish.cramped(helper.getLevel(), float0.add(0.0D, -0.4D, 0.0D)), "a one-block pool is cramped");
        // Some fish of other mods have no creature to swim in: those bite at once in any water.
        boolean vanilla = !com.pockyl.handson_fishing.compat.Tide.loaded() && !com.pockyl.handson_fishing.compat.Starcatcher.loaded()
                && !com.pockyl.handson_fishing.compat.Aquaculture.loaded() && !com.pockyl.handson_fishing.compat.HybridAquatic.loaded()
                && !com.pockyl.handson_fishing.compat.StardewFishing.loaded();
        int nibbled = 0;
        for (int i = 0; i < 40; i++) {
            net.minecraft.world.entity.player.Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(float0.x, float0.y + 0.2D, float0.z - 1.5D);
            ItemStack rod = Anglers.rod(com.pockyl.handson_fishing.look.RodMaterial.WOODEN, false, true);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, rod);
            TackleEntity tackle = TackleEntity.placed(player, rod, float0, TackleState.WAIT);
            tackle.onLine().somethingComes(null, false);
            check(helper, !vanilla || tackle.state() != TackleState.NIBBLE, "a fish bit at once in a one-block pool");
            for (int again = 0; again < 6 && tackle.state() == TackleState.WAIT; again++) {
                tackle.onLine().somethingComes(null, false);
            }
            nibbled += tackle.state() == TackleState.NIBBLE ? 1 : 0;
            tackle.discard();
        }
        check(helper, nibbled > 0, "the next bite there is a fish's");
        helper.succeed();
    }
}
