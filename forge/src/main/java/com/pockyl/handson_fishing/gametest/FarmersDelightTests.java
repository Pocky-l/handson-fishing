package com.pockyl.handson_fishing.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import vectorwing.farmersdelight.common.block.entity.CuttingBoardBlockEntity;
import vectorwing.farmersdelight.common.registry.ModBlocks;
import vectorwing.farmersdelight.common.registry.ModItems;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.angler.Fillets;
import com.pockyl.handson_fishing.compat.Aquaculture;

import java.util.List;

import static com.pockyl.handson_fishing.gametest.FightTests.check;

/**
 * The game tests that need Farmer's Delight: its cutting board pays a weighed fish by its size. Registered only when it is installed
 * ({@link #register}); {@code runGameTestServerFarmersDelight} runs these, {@code runGameTestServerFarmersDelight12} with its 1.2
 * and Aquaculture.
 */
@PrefixGameTestTemplate(false)
public final class FarmersDelightTests {
    private FarmersDelightTests() {
    }

    public static void register(RegisterGameTestsEvent event) {
        if (ModList.get().isLoaded("farmersdelight")) {
            event.register(FarmersDelightTests.class);
        }
    }

    /** A big cod gives more slices, a giant several stacks; a plain, a small and a hand-killed one what the recipe says. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", timeoutTicks = 20)
    public static void boardPaysBySize(GameTestHelper helper) {
        Item slice = ModItems.COD_SLICE.get();
        check(helper, cut(helper, new ItemStack(Items.COD), slice) == 2, "a plain cod gives the recipe's two slices");
        check(helper, cut(helper, weighed(Catches.minWeight(Items.COD), false), slice) == 2, "a small cod gives no less");
        ItemStack big = weighed(Catches.weightAt(Items.COD, 2.0D), false);
        int slices = cut(helper, big, slice);
        check(helper, slices == 5 || slices == 6, "a cod twice its size gives nearly three times as many: " + slices);
        ItemStack giant = weighed(Catches.weightAt(Items.COD, 12.0D), true);
        int many = cut(helper, giant, slice);
        check(helper, many > 64 && Math.abs(many - 2 * Fillets.boardShare(giant)) <= 1.0D, "a giant gives more than a stack: " + many);
        check(helper, cut(helper, new ItemStack(Items.BEEF), ModItems.MINCED_BEEF.get()) == 2, "beef is cut as before");
        helper.succeed();
    }

    /** The tooltip of a cod or a salmon of any weight says what comes off the board, and off the crafting table with Aquaculture. */
    @GameTest(templateNamespace = HandsOnFishing.MOD_ID, template = "empty", timeoutTicks = 20)
    public static void tooltipSaysWhatTheKnifeGives(GameTestHelper helper) {
        for (Item kind : List.of(Items.COD, Items.SALMON)) {
            Item slice = kind == Items.COD ? ModItems.COD_SLICE.get() : ModItems.SALMON_SLICE.get();
            for (double size : new double[] {0.6D, 0.8D, 1.0D, 1.2D, 1.45D, 1.8D, 2.4D, 4.0D, 9.0D}) {
                ItemStack fish = weighed(kind, Catches.weightAt(kind, size), size > 3.0D);
                List<Component> told = Fillets.told(helper.getLevel(), fish);
                check(helper, told.size() == (Aquaculture.loaded() ? 2 : 1), "a line for each way to cut " + kind + ": " + told);
                int slices = cut(helper, fish, slice);
                check(helper, slices == number(told.get(told.size() - 1)), kind + " x" + size + " gives " + slices + " on the board: " + told);
                if (Aquaculture.loaded()) {
                    int fillets = FilletTests.cutUp(helper, fish);
                    check(helper, fillets == number(told.get(0)), kind + " x" + size + " gives " + fillets + " when crafted: " + told);
                }
            }
        }
        helper.succeed();
    }

    /** The number a line of the tooltip says. */
    private static int number(Component line) {
        return (Integer) ((TranslatableContents) line.getContents()).getArgs()[0];
    }

    private static ItemStack weighed(double weight, boolean giant) {
        return weighed(Items.COD, weight, giant);
    }

    private static ItemStack weighed(Item kind, double weight, boolean giant) {
        ItemStack fish = new ItemStack(kind);
        Catches.write(fish, weight, weight / Catches.maxWeight(kind), giant);
        return fish;
    }

    /** How many of {@code wanted} come off a board {@code stack} is cut on with a knife. */
    private static int cut(GameTestHelper helper, ItemStack stack, Item wanted) {
        BlockPos at = new BlockPos(1, 2, 1);
        helper.setBlock(at, ModBlocks.CUTTING_BOARD.get());
        CuttingBoardBlockEntity board = (CuttingBoardBlockEntity) helper.getBlockEntity(at);
        Player cook = helper.makeMockPlayer();
        // Laid down through its slot: the board's own addItem answers differently before Farmer's Delight 1.3.0.
        IItemHandler slot = board.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        check(helper, slot.insertItem(0, stack.copy(), false).isEmpty() && board.processStoredItemUsingTool(new ItemStack(ModItems.IRON_KNIFE.get()), cook),
                "the board cuts " + stack);
        int count = 0;
        for (ItemEntity lying : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(at)).inflate(2.0D))) {
            ItemStack item = lying.getItem();
            check(helper, item.getCount() <= item.getMaxStackSize(), "no stack is over its size: " + item);
            count += item.is(wanted) ? item.getCount() : 0;
            lying.discard();
        }
        return count;
    }
}
