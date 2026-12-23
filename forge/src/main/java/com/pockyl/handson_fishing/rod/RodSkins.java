package com.pockyl.handson_fishing.rod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The skins of the rod's blank: Starcatcher's rod and tackle templates, which dressed only its own rods. One carried to the rod in its
 * scene gives the blank another look (a body model of our own, {@code item/rod/body/skin/<name>}) and one point of one stat; the
 * blank's material, its strength and its parts stay. Another template takes its place and the old one comes back.
 *
 * <p>Known by item id, no Starcatcher class touched. The rod keeps the skin's name only, so a dressed rod stays as it is when
 * Starcatcher is taken out of the pack.
 */
public final class RodSkins {
    private static final String STARCATCHER = "starcatcher";
    private static final String SKIN_TEMPLATE = "_skin_smithing_template";
    private static final String TEMPLATE = "_smithing_template";

    /** Each skin and the one stat it gives a point of: never strength, which only the blank, the reel and the line give. */
    private static final Map<String, Stat> SKINS = new TreeMap<>(Map.ofEntries(
            // Crystal and iron touch the hand: a nibble is felt.
            Map.entry("azure_crystal", Stat.SENSITIVITY),
            Map.entry("survivor", Stat.SENSITIVITY),
            // Light in the air.
            Map.entry("bamboo", Stat.CAST),
            Map.entry("sky", Stat.CAST),
            // Fish hardly see it.
            Map.entry("clear", Stat.STEALTH),
            Map.entry("iceborn", Stat.STEALTH),
            Map.entry("naturalist", Stat.STEALTH),
            // Bright and alive: fish come to look sooner.
            Map.entry("colorful", Stat.BITE),
            Map.entry("frog", Stat.BITE),
            Map.entry("lush_glowberry", Stat.BITE),
            // Kind to the hands.
            Map.entry("humble", Stat.COMFORT),
            Map.entry("slimed", Stat.COMFORT),
            Map.entry("valley", Stat.COMFORT),
            // Hard and heavy: the reel's drag holds longer.
            Map.entry("magmaforged", Stat.DRAG),
            Map.entry("obsidian", Stat.DRAG),
            // Treasure of the sea.
            Map.entry("king", Stat.LUCK),
            Map.entry("kimbe", Stat.LUCK),
            Map.entry("pearl", Stat.LUCK),
            // What big fish left behind.
            Map.entry("boner", Stat.TROPHY),
            Map.entry("sharktooth", Stat.TROPHY)));

    private RodSkins() {
    }

    /** Every skin's name, as its body model is named. */
    public static List<String> names() {
        return List.copyOf(SKINS.keySet());
    }

    /** The skin a stack is the template of; null for anything else. */
    @Nullable
    public static String of(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || !STARCATCHER.equals(id.getNamespace())) {
            return null;
        }
        String path = id.getPath();
        String name = path.endsWith(SKIN_TEMPLATE) ? path.substring(0, path.length() - SKIN_TEMPLATE.length())
                : path.endsWith(TEMPLATE) ? path.substring(0, path.length() - TEMPLATE.length()) : null;
        return name != null && SKINS.containsKey(name) ? name : null;
    }

    /** The template of a skin; empty without Starcatcher. */
    @SuppressWarnings("removal")
    public static ItemStack template(@Nullable String skin) {
        if (skin == null) {
            return ItemStack.EMPTY;
        }
        for (String suffix : new String[] {SKIN_TEMPLATE, TEMPLATE}) {
            ResourceLocation id = new ResourceLocation(STARCATCHER, skin + suffix);
            if (ForgeRegistries.ITEMS.containsKey(id)) {
                Item item = ForgeRegistries.ITEMS.getValue(id);
                return item == null ? ItemStack.EMPTY : new ItemStack(item);
            }
        }
        return ItemStack.EMPTY;
    }

    /** What a skin gives the rod; nothing for none or one not known. */
    public static TackleTable.Part part(@Nullable String skin) {
        Stat stat = skin == null ? null : SKINS.get(skin);
        return stat == null ? TackleTable.Part.NONE : new TackleTable.Part(Map.of(stat, 1), List.of());
    }

    /** Whether {@code carried} is a template that would change this rod's look. */
    public static boolean fits(ItemStack rod, ItemStack carried) {
        String skin = of(carried);
        return skin != null && rod.getItem() instanceof RodItem && !skin.equals(RodData.skin(rod));
    }

    /**
     * Dresses the rod in the skin {@code carried} is the template of and takes one of it. Returns the template of the skin it had,
     * for the angler to have back (empty for a bare blank); null, and nothing changed, when it does not {@linkplain #fits fit}.
     */
    @Nullable
    public static ItemStack dress(ItemStack rod, ItemStack carried) {
        if (!fits(rod, carried)) {
            return null;
        }
        ItemStack old = template(RodData.skin(rod));
        RodData.setSkin(rod, of(carried));
        carried.shrink(1);
        return old;
    }
}
