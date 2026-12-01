package com.pockyl.handson_fishing.registry;

import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;

import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.LineStyle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.LineItem;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.SpoonItem;

import java.util.List;

/** The mod's items: the rod (crafted as a bare blank) and the parts put on it: reels, lines, floats and spoons. */
public final class FishingItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(BuiltInRegistries.ITEM, HandsOnFishing.MOD_ID);

    public static final DeferredHolder<Item, RodItem> ROD = ITEMS.register("rod", () -> new RodItem(new Item.Properties()));
    /** The angler's journal: used, it opens before the eyes with every fish, where and on what it bites, and the angler's goals. */
    public static final DeferredHolder<Item, Item> JOURNAL = ITEMS.register("angler_journal", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> WOODEN_REEL = reel("wooden");
    public static final DeferredHolder<Item, Item> COPPER_REEL = reel("copper");
    public static final DeferredHolder<Item, Item> IRON_REEL = reel("iron");
    public static final DeferredHolder<Item, Item> GOLDEN_REEL = reel("golden");
    public static final DeferredHolder<Item, Item> PRISMARINE_REEL = reel("prismarine");
    public static final DeferredHolder<Item, Item> NEPTUNIUM_REEL = reel("neptunium");

    public static final DeferredHolder<Item, LineItem> SILK_LINE = line("silk", LineStyle.SILK, DyeColor.WHITE);
    public static final DeferredHolder<Item, LineItem> BRAIDED_LINE = line("braided", LineStyle.BRAIDED, DyeColor.GREEN);
    public static final DeferredHolder<Item, LineItem> GLOW_LINE = line("glow", LineStyle.GLOW, DyeColor.CYAN);

    public static final DeferredHolder<Item, FloatItem> QUILL_FLOAT = floatOf("quill", DyeColor.RED);
    public static final DeferredHolder<Item, FloatItem> CORK_FLOAT = floatOf("cork", DyeColor.RED);
    public static final DeferredHolder<Item, FloatItem> GLOW_FLOAT = floatOf("glow", DyeColor.YELLOW);
    public static final DeferredHolder<Item, FloatItem> DUCK_FLOAT = floatOf("duck", DyeColor.YELLOW);
    public static final DeferredHolder<Item, FloatItem> TOADSTOOL_FLOAT = floatOf("toadstool", DyeColor.RED);
    public static final DeferredHolder<Item, FloatItem> PUFFER_FLOAT = floatOf("puffer", DyeColor.YELLOW);

    public static final DeferredHolder<Item, SpoonItem> IRON_SPOON = spoon("iron", DyeColor.RED);
    public static final DeferredHolder<Item, SpoonItem> COPPER_SPOON = spoon("copper", DyeColor.GREEN);
    public static final DeferredHolder<Item, SpoonItem> GOLDEN_SPOON = spoon("golden", DyeColor.BLACK);

    /** The reels in the order the tab shows them. */
    public static final List<DeferredHolder<Item, Item>> REEL_ITEMS = List.of(WOODEN_REEL, COPPER_REEL, IRON_REEL, GOLDEN_REEL, PRISMARINE_REEL,
            NEPTUNIUM_REEL);
    public static final List<DeferredHolder<Item, LineItem>> LINES = List.of(SILK_LINE, BRAIDED_LINE, GLOW_LINE);
    public static final List<DeferredHolder<Item, FloatItem>> FLOATS = List.of(QUILL_FLOAT, CORK_FLOAT, GLOW_FLOAT, DUCK_FLOAT, TOADSTOOL_FLOAT,
            PUFFER_FLOAT);
    public static final List<DeferredHolder<Item, SpoonItem>> SPOONS = List.of(IRON_SPOON, COPPER_SPOON, GOLDEN_SPOON);

    /** What goes on the rod's reel seat. */
    public static final TagKey<Item> REELS = ItemTags.create(HandsOnFishing.id("reels"));

    private FishingItems() {
    }

    /** A reel, {@code <kind>_reel}: its models are {@code item/rod/reel/<kind>}. */
    private static DeferredHolder<Item, Item> reel(String kind) {
        return ITEMS.register(kind + "_reel", () -> new Item(new Item.Properties().stacksTo(16)));
    }

    private static DeferredHolder<Item, LineItem> line(String kind, LineStyle style, DyeColor color) {
        return ITEMS.register(kind + "_line", () -> new LineItem(new Item.Properties().stacksTo(16), style, DyeRamps.dyeColor(color)));
    }

    /** A float, {@code <kind>_float}, undyed in one dye's colour: its models are {@code item/rod/float/<kind>}. */
    private static DeferredHolder<Item, FloatItem> floatOf(String kind, DyeColor color) {
        return ITEMS.register(kind + "_float", () -> new FloatItem(new Item.Properties().stacksTo(16), kind, DyeRamps.dyeColor(color)));
    }

    /** A spoon, {@code <metal>_spoon}, painted in one dye's colour until dyed: its models are {@code item/rod/lure/<metal>_spoon}. */
    private static DeferredHolder<Item, SpoonItem> spoon(String metal, DyeColor color) {
        return ITEMS.register(metal + "_spoon", () -> new SpoonItem(new Item.Properties().stacksTo(16), metal, DyeRamps.dyeColor(color)));
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        // 1.21.1: Aquaculture's slots of a rod (hook, bait, line, bobber) are an item capability it gives its own rods only.
        modBus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> event.registerItem(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM,
                (stack, context) -> new com.teammetallurgy.aquaculture.item.AquaFishingRodItem.FishingRodEquipmentHandler(stack), ROD.get()));
        // Our items live only in Aquaculture's tab, beside the host's tackle: a player looks for fishing gear there.
        modBus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == com.teammetallurgy.aquaculture.Aquaculture.GROUP.getKey()) {
                fillTab(event);
            }
        });
    }

    /** A bare blank of every material (creative players skip the installing), then the parts. */
    private static void fillTab(CreativeModeTab.Output output) {
        for (RodMaterial material : RodMaterial.values()) {
            ItemStack blank = new ItemStack(ROD.get());
            if (material != RodMaterial.WOODEN) {
                RodData.setMaterial(blank, material);
            }
            output.accept(blank);
        }
        REEL_ITEMS.forEach(reel -> output.accept(reel.get()));
        LINES.forEach(line -> output.accept(line.get()));
        FLOATS.forEach(item -> output.accept(item.get()));
        SPOONS.forEach(item -> output.accept(item.get()));
        output.accept(JOURNAL.get());
    }
}
