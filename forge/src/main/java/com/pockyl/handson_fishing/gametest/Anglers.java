package com.pockyl.handson_fishing.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.registry.FishingItems;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.station.RodSlots;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import com.pockyl.handson_fishing.tackle.TackleState;

import java.util.UUID;

/**
 * Anglers for the tests: one on the bank of the test pool (structure {@code pool}: 9 x 9 inside a glass rim, the tests pour the
 * water a block deep) with a rigged rod in hand and its tackle out on the water, five blocks out on a reel, three on a pole's line.
 */
final class Anglers {
    /** The rod's tip less the angler's eyes, the rod held out over the water in a tracked hand. */
    static final Vec3 TIP = new Vec3(0.0D, -0.1D, 1.4D);

    private Anglers() {
    }

    /** A survival mock player; {@code joined}: a player logged in to the server instead (advancements need one). */
    static Out out(GameTestHelper helper, RodMaterial material, boolean reel, boolean joined) {
        return out(helper, material, reel, joined, false);
    }

    /** {@code deep}: the pool two blocks deep, so a fish swimming in has room under the hook. */
    static Out out(GameTestHelper helper, RodMaterial material, boolean reel, boolean joined, boolean deep) {
        pour(helper);
        if (deep) {
            deepen(helper);
        }
        Player player = onBank(helper, joined);
        ItemStack rod = rod(material, reel, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        Vec3 out = helper.absoluteVec(new Vec3(5.5D, 1.85D, reel ? 5.5D : 3.5D));
        TackleEntity tackle = TackleEntity.placed(player, rod, out, TackleState.WAIT);
        return new Out(player, tackle);
    }

    /**
     * The pool's water, a block deep. It takes the place of the structure's stone floor (the helper counts from the structure
     * block, a block under it), so a floor goes under it first: without one the water ran out under the rim and a fish could come
     * from outside the pool and get stuck at its wall.
     */
    static void pour(GameTestHelper helper) {
        for (int x = 0; x <= 10; x++) {
            for (int z = 0; z <= 10; z++) {
                helper.setBlock(x, 0, z, Blocks.STONE);
            }
        }
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                helper.setBlock(x, 1, z, Blocks.WATER);
            }
        }
    }

    /** A second block of water under the pool's, on a floor of its own. */
    static void deepen(GameTestHelper helper) {
        for (int x = 0; x <= 10; x++) {
            for (int z = 0; z <= 10; z++) {
                helper.setBlock(x, -1, z, Blocks.STONE);
            }
        }
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 9; z++) {
                helper.setBlock(x, 0, z, Blocks.WATER);
            }
        }
    }

    /** Takes the fish out of the pool: one left behind would swim into the tests after it. */
    static void clearFish(GameTestHelper helper) {
        AABB pool = new AABB(helper.absolutePos(new BlockPos(5, 1, 5))).inflate(8.0D);
        helper.getLevel().getEntitiesOfClass(AbstractFish.class, pool).forEach(Entity::discard);
    }

    /** An angler on the pool's bank, looking out over it and down a little. */
    static Player onBank(GameTestHelper helper, boolean joined) {
        ServerLevel level = helper.getLevel();
        Vec3 bank = helper.absoluteVec(new Vec3(5.5D, 2.0D, 0.5D));
        if (!joined) {
            Player player = helper.makeMockPlayer();
            player.moveTo(bank.x, bank.y, bank.z, 0.0F, 30.0F);
            return player;
        }
        ServerPlayer joining = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "test-angler"));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        channel.attr(Connection.ATTRIBUTE_PROTOCOL).set(ConnectionProtocol.PLAY);
        level.getServer().getPlayerList().placeNewPlayer(connection, joining);
        joining.teleportTo(level, bank.x, bank.y, bank.z, 0.0F, 30.0F);
        return joining;
    }

    /** Our rod of {@code material} with a line, a float when {@code floats}, and a reel when {@code reel}. */
    static ItemStack rod(RodMaterial material, boolean reel, boolean floats) {
        ItemStack rod = new ItemStack(FishingItems.ROD.get());
        RodData.setMaterial(rod, material);
        if (reel) {
            RodData.setReel(rod, new ItemStack(FishingItems.WOODEN_REEL.get()));
        }
        RodTackle.slots(rod).setStackInSlot(RodSlots.LINE, new ItemStack(Items.STRING));
        if (floats) {
            RodTackle.slots(rod).setStackInSlot(RodSlots.BOBBER, plainFloat());
        }
        return rod;
    }

    /**
     * A float that leaves the cast and the bite as they are: Aquaculture's bobber, else the duck (only luck and stealth, which no
     * test of the cast or the bite reads).
     */
    static ItemStack plainFloat() {
        return com.pockyl.handson_fishing.compat.Aquaculture.loaded() ? new ItemStack(item("aquaculture", "bobber"))
                : new ItemStack(FishingItems.DUCK_FLOAT.get());
    }

    /** Aquaculture's fish of this name when it is installed, else the vanilla fish that stands in for it. */
    static Item kind(String aquaculture, Item vanilla) {
        return com.pockyl.handson_fishing.compat.Aquaculture.loaded() ? item("aquaculture", aquaculture) : vanilla;
    }

    @SuppressWarnings("removal")
    static Item item(String namespace, String path) {
        return BuiltInRegistries.ITEM.get(new ResourceLocation(namespace, path));
    }

    /** An angler and the tackle they have out. */
    record Out(Player player, TackleEntity tackle) {
        ItemStack rod() {
            return player.getMainHandItem();
        }

        /** A click of the rod in hand. */
        void use() {
            rod().use(player.level(), player, InteractionHand.MAIN_HAND);
        }

        /** A click, and whether the tackle took it (a strike, the reel) rather than the rod taking it back. */
        boolean useTaken() {
            return tackle.use(player);
        }

        /** Use held down this tick (the game repeats a held use every 4 ticks; a use every tick is the same to the reel). */
        void reel() {
            use();
        }

        void leave(GameTestHelper helper) {
            if (!tackle.isRemoved()) {
                tackle.discard();
            }
            if (player instanceof ServerPlayer joined) {
                helper.getLevel().getServer().getPlayerList().remove(joined);
            }
        }
    }
}
