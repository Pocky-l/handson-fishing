package com.pockyl.handson_fishing.gametest;


import com.teammetallurgy.aquaculture.entity.AquaFishingHookEntity;
import com.teammetallurgy.aquaculture.init.AquaEntities;
import com.teammetallurgy.aquaculture.item.AquaFishingRodItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import com.pockyl.handson_fishing.look.DyeRamps;
import com.pockyl.handson_fishing.look.RodMaterial;
import com.pockyl.handson_fishing.look.RodTints;
import com.pockyl.handson_fishing.rod.RodParts;
import com.pockyl.handson_fishing.tackle.AnglerLink;

import java.util.List;

/** The rod's look as a server can check it: what the stack carries, read through Aquaculture, and the bobber it casts. */
final class RodTests {
    private RodTests() {
    }

    /**
     * The library reads every scene, with what it says of the angler's model: a scene it refuses opens no station, and only a
     * client would say so. Read as the library reads it there: templates and repeats first, then its codec.
     */
    public static void everySceneIsRead(GameTestHelper helper) {
        for (String name : new String[] {"rod", "journal"}) {
            String path = "/assets/handson_fishing/diegesis/scenes/" + name + ".json";
            try (java.io.InputStream in = RodTests.class.getResourceAsStream(path)) {
                helper.assertTrue(in != null, "scene " + path + " is there");
                com.google.gson.JsonElement root = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                com.mojang.serialization.DataResult<com.pockyl.diegesis.api.scene.SceneDefinition> read =
                        com.pockyl.diegesis.impl.scene.NodeTemplates.expand(root, RodTests::template).flatMap(expanded ->
                                com.pockyl.diegesis.api.scene.SceneDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, expanded));
                // The error alone: a scene that is half read comes with all of itself after it.
                String error = read.error().map(partial -> partial.message()).orElse("");
                helper.assertTrue(read.error().isEmpty(), "the scene " + name + " is read: " + error.substring(0, Math.min(400, error.length())));
            } catch (java.io.IOException exception) {
                helper.fail("scene " + path + " could not be read: " + exception);
            }
        }
        helper.succeed();
    }

    /**
     * Punchy! leaves both hands to the game while the rod is held: the rod's own first-person motion, the free hand on the reel and
     * the hand that unhooks a fish are drawn there. Its rule file has to be read and to name the rod, which a renamed item would lose.
     */
    public static void punchyLeavesTheRodToTheGame(GameTestHelper helper) {
        String path = "/assets/handson_fishing/punchy_rules/rod.json";
        try (java.io.InputStream in = RodTests.class.getResourceAsStream(path)) {
            helper.assertTrue(in != null, "Punchy's rule " + path + " is there");
            com.google.gson.JsonObject rule = com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            java.util.Set<String> named = new java.util.HashSet<>();
            rule.getAsJsonObject("leave_both_hands_to_minecraft").getAsJsonArray("items").forEach(item -> named.add(item.getAsString()));
            helper.assertTrue(named.remove(BuiltInRegistries.ITEM.getKey(com.pockyl.handson_fishing.registry.FishingItems.ROD.get()).toString()),
                    "Punchy's rule names the rod");
            java.util.Set<String> retired = new java.util.HashSet<>();
            com.pockyl.handson_fishing.rod.RetiredRods.rods().keySet().forEach(id -> retired.add(id.toString()));
            helper.assertTrue(named.equals(retired), "Punchy's rule names every retired rod drawn as ours and nothing else: " + named + ", " + retired);
        } catch (java.io.IOException | RuntimeException exception) {
            helper.fail("Punchy's rule " + path + " could not be read: " + exception);
        }
        helper.succeed();
    }

    /** A node template of this mod or of the library, off the classpath; null for none. */
    private static com.google.gson.JsonObject template(net.minecraft.resources.Identifier id) {
        String path = "/assets/" + id.getNamespace() + "/" + com.pockyl.diegesis.impl.scene.NodeTemplates.DIR + "/" + id.getPath() + ".json";
        try (java.io.InputStream in = RodTests.class.getResourceAsStream(path)) {
            return in == null ? null : com.google.gson.JsonParser.parseReader(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException exception) {
            return null;
        }
    }

    /**
     * The parts are what Aquaculture's own handler holds (the slots its tackle box fills), they come along on a copy of the stack
     * (as a client receives it), and they follow every change of the tackle.
     */
    static void partsFromAquaculture(GameTestHelper helper) {
        ItemStack rod = withSlots(new ItemStack(item("aquaculture", "iron_fishing_rod")));
        RodParts bare = RodParts.of(rod);
        check(helper, bare != null && bare.material() == RodMaterial.IRON && bare.hook() == null && bare.bait() == null,
                "a bare iron rod has nothing on it: " + bare);
        check(helper, bare.lineColor() == DyeRamps.AQUACULTURE_LINE && bare.bobberColor() == DyeRamps.AQUACULTURE_BOBBER,
                "a bare rod wears Aquaculture's own colours");

        AquaSlots tackle = new AquaSlots(rod);
        tackle.setStackInSlot(0, new ItemStack(item("aquaculture", "gold_hook")));
        tackle.setStackInSlot(1, new ItemStack(item("aquaculture", "worm")));
        tackle.setStackInSlot(2, dyed(item("aquaculture", "fishing_line"), DyeColor.LIME));
        tackle.setStackInSlot(3, dyed(item("aquaculture", "bobber"), DyeColor.BLUE));
        RodParts parts = RodParts.of(rod);
        check(helper, parts != null && "gold".equals(parts.hook()) && parts.bait() == item("aquaculture", "worm"),
                "the hook and bait put in through Aquaculture's handler: " + parts);
        check(helper, parts.lineColor() == DyeRamps.dyeColor(DyeColor.LIME), String.format("a lime line: %06X", parts.lineColor()));
        check(helper, parts.bobberColor() == DyeRamps.dyeColor(DyeColor.BLUE), String.format("a blue bobber: %06X", parts.bobberColor()));
        check(helper, parts.tint(RodTints.LINE + 1) == DyeRamps.of(DyeRamps.dyeColor(DyeColor.LIME)).base()
                && parts.tint(RodTints.CAP) == DyeRamps.of(DyeRamps.dyeColor(DyeColor.BLUE)).light(), "the tints take the ramps' tones");

        RodParts copied = RodParts.of(rod.copy());
        check(helper, parts.equals(copied), "a copy of the stack carries the same parts: " + copied);

        tackle.setStackInSlot(3, ItemStack.EMPTY);
        tackle.setStackInSlot(0, new ItemStack(item("aquaculture", "nether_star_hook")));
        RodParts changed = RodParts.of(rod);
        check(helper, changed != null && "nether_star".equals(changed.hook()) && changed.bobberColor() == DyeRamps.AQUACULTURE_BOBBER,
                "a change of the tackle shows at once: " + changed);

        RodParts vanilla = RodParts.of(new ItemStack(Items.FISHING_ROD));
        check(helper, vanilla != null && vanilla.material() == RodMaterial.WOODEN && vanilla.equals(RodParts.plain(RodMaterial.WOODEN)),
                "vanilla's rod has the plain parts");
        check(helper, RodParts.of(new ItemStack(Items.STICK)) == null, "a stick is no rod");
        helper.succeed();
    }

    /**
     * An Aquaculture rod casts Aquaculture's own bobber, untouched by the mod (its own bite, its own look), carrying the rod's
     * tackle; the mod's tackle is never cast from it.
     */
    static void aquacultureRodsKeepTheirBobber(GameTestHelper helper) {
        ItemStack rod = withSlots(new ItemStack(item("aquaculture", "diamond_fishing_rod")));
        AquaSlots tackle = new AquaSlots(rod);
        tackle.setStackInSlot(0, new ItemStack(item("aquaculture", "iron_hook")));
        tackle.setStackInSlot(3, dyed(item("aquaculture", "bobber"), DyeColor.PINK));
        Player player = helper.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        player.snapTo(helper.absoluteVec(new Vec3(1.5D, 2.0D, 1.5D)));
        player.setItemInHand(InteractionHand.MAIN_HAND, rod);
        rod.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        if (!(player.fishing instanceof AquaFishingHookEntity bobber)) {
            helper.fail("The rod cast nothing: " + player.fishing);
            return;
        }
        try {
            check(helper, bobber.getType() == AquaEntities.BOBBER.get(), "the cast bobber is Aquaculture's own: " + bobber.getType());
            check(helper, !AnglerLink.fishing(player), "no tackle of the mod's is out");
            check(helper, bobber.hasHook() && "iron".equals(bobber.getHook().getName()), "it carries the rod's hook");
            check(helper, RodParts.color(bobber.getBobber(), 0) == DyeRamps.dyeColor(DyeColor.PINK), "it carries the rod's bobber");
        } finally {
            bobber.discard();
        }
        helper.succeed();
    }

    /**
     * 1.21.1: Aquaculture's handler saves a rod's slots only into a stack that carries its {@code rod_inventory}, and its own rods
     * are made without one (they get it in its tackle box): given here as a box would.
     */
    private static ItemStack withSlots(ItemStack rod) {
        rod.set(com.teammetallurgy.aquaculture.init.AquaDataComponents.ROD_INVENTORY.get(),
                net.minecraft.world.item.component.ItemContainerContents.EMPTY);
        return rod;
    }

    private static ItemStack dyed(Item item, DyeColor color) {
        return com.pockyl.handson_fishing.rod.Dyes.dye(new ItemStack(item), List.of(DyeItem.byColor(color)));
    }

    @SuppressWarnings("removal")
    private static Item item(String namespace, String path) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static void check(GameTestHelper helper, boolean condition, String what) {
        if (!condition) {
            helper.fail(what);
        }
    }

    /** Aquaculture's own rods keep their slots in its {@code rod_inventory}: set there as its handler does. */
    private record AquaSlots(ItemStack rod) {
        void setStackInSlot(int slot, ItemStack stack) {
            var component = com.teammetallurgy.aquaculture.init.AquaDataComponents.ROD_INVENTORY.get();
            var contents = rod.getOrDefault(component, net.minecraft.world.item.component.ItemContainerContents.EMPTY);
            List<ItemStack> slots = new java.util.ArrayList<>();
            for (int i = 0; i < 4; i++) {
                slots.add(i == slot ? stack.copy() : i < contents.getSlots() ? contents.getStackInSlot(i) : ItemStack.EMPTY);
            }
            rod.set(component, net.minecraft.world.item.component.ItemContainerContents.fromItems(slots));
        }
    }
}
