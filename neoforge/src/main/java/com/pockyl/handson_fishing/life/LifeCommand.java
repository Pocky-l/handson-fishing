package com.pockyl.handson_fishing.life;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * {@code /angler life gulp|feed|leap|hunt}: the living fish within 16 blocks do it at their next chance, so a tester sees a rare
 * leap or hunt without waiting for it. Operators only; added to the {@code /angler} command.
 */
public final class LifeCommand {
    private static final double NEAR = 16.0D;

    private LifeCommand() {
    }

    public static void onRegister(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("angler").requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("life")
                        .then(Commands.literal("gulp").executes(context -> ask(context, "gulp", LifeCommand::small, FishMind::wantGulp)))
                        .then(Commands.literal("feed").executes(context -> ask(context, "feed",
                                fish -> FishMind.of(fish).bottomFeeder(), FishMind::wantFeed)))
                        .then(Commands.literal("leap").executes(context -> ask(context, "leap", LifeCommand::small, FishMind::wantLeap)))
                        .then(Commands.literal("hunt").executes(context -> ask(context, "hunt",
                                fish -> FishMind.of(fish).predator(), FishMind::wantHunt)))));
    }

    /** A fish, not a big swimmer of the {@code lively} tag: those only hunt. */
    private static boolean small(WaterAnimal fish) {
        return fish instanceof AbstractFish;
    }

    private static int ask(CommandContext<CommandSourceStack> context, String what, Predicate<WaterAnimal> which,
            Consumer<FishMind> want) {
        CommandSourceStack source = context.getSource();
        Vec3 at = source.getPosition();
        List<WaterAnimal> fish = source.getLevel().getEntitiesOfClass(WaterAnimal.class, new AABB(at, at).inflate(NEAR),
                one -> FishMind.has(one) && FishMind.free(one) && which.test(one));
        fish.forEach(one -> want.accept(FishMind.of(one)));
        String key = "commands." + HandsOnFishing.MOD_ID + ".life." + (fish.isEmpty() ? "none" : what);
        source.sendSuccess(() -> Component.translatable(key, fish.size()), true);
        return fish.size();
    }
}
