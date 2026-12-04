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
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

import com.pockyl.handson_fishing.rod.RodTackle;
import com.pockyl.handson_fishing.HandsOnFishing;
import com.pockyl.handson_fishing.compat.Aquaculture;
import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.LineStyle;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.rod.FloatItem;
import com.pockyl.handson_fishing.rod.HookItem;
import com.pockyl.handson_fishing.rod.HookKind;
import com.pockyl.handson_fishing.rod.LineItem;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodItem;
import com.pockyl.handson_fishing.rod.SpoonItem;

import java.util.List;

/** The mod's items: the rod (crafted as a bare blank) and the parts put on it: reels, lines, floats, hooks and spoons. */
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

    /** The first rod's hook, and two for a rod without Aquaculture's (with it, its own iron and gold hooks take their place). */
    public static final DeferredHolder<Item, HookItem> BONE_HOOK = hook(HookKind.BONE);
    public static final DeferredHolder<Item, HookItem> IRON_HOOK = hook(HookKind.IRON);
    public static final DeferredHolder<Item, HookItem> GOLD_HOOK = hook(HookKind.GOLD);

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
    public static final List<DeferredHolder<Item, HookItem>> HOOKS = List.of(BONE_HOOK, IRON_HOOK, GOLD_HOOK);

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

    /** A hook, {@code <name>_hook}: on the rod it is drawn as {@code item/rod/hook/<name>}. */
    private static DeferredHolder<Item, HookItem> hook(HookKind kind) {
        return ITEMS.register(kind.name() + "_hook", () -> new HookItem(new Item.Properties().stacksTo(16), kind));
    }

    /** A spoon, {@code <metal>_spoon}, painted in one dye's colour until dyed: its models are {@code item/rod/lure/<metal>_spoon}. */
    private static DeferredHolder<Item, SpoonItem> spoon(String metal, DyeColor color) {
        return ITEMS.register(metal + "_spoon", () -> new SpoonItem(new Item.Properties().stacksTo(16), metal, DyeRamps.dyeColor(color)));
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        // 1.21.1: a rod's slots as an item handler, for whatever asks a stack for one (Aquaculture's tackle box among them).
        modBus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> event.registerItem(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ITEM, (stack, context) -> RodTackle.slots(stack), ROD.get()));
        if (Aquaculture.loaded()) {
            // With Aquaculture our items live only in its tab, beside its tackle: a player looks for fishing gear there.
            modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
                if (event.getTabKey() == Aquaculture.tab()) {
                    fillTab(event);
                }
            });
        } else {
            PockyModsTab.register(modBus, () -> new ItemStack(ROD.get()), FishingItems::fillTab);
        }
    }

    /** A bare blank of every material there is (creative players skip the installing), then the parts. */
    private static void fillTab(CreativeModeTab.Output output) {
        boolean aquaculture = Aquaculture.loaded();
        for (RodMaterial material : RodMaterial.values()) {
            if (material == RodMaterial.NEPTUNIUM && !aquaculture) {
                continue;
            }
            ItemStack blank = new ItemStack(ROD.get());
            if (material != RodMaterial.WOODEN) {
                RodData.setMaterial(blank, material);
            }
            output.accept(blank);
        }
        REEL_ITEMS.stream().filter(reel -> aquaculture || reel != NEPTUNIUM_REEL).forEach(reel -> output.accept(reel.get()));
        LINES.forEach(line -> output.accept(line.get()));
        FLOATS.forEach(item -> output.accept(item.get()));
        HOOKS.stream().filter(hook -> !aquaculture || hook == BONE_HOOK).forEach(hook -> output.accept(hook.get()));
        SPOONS.forEach(item -> output.accept(item.get()));
        output.accept(JOURNAL.get());
    }
}
