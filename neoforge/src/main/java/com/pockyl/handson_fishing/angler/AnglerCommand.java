package com.pockyl.handson_fishing.angler;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import com.pockyl.handson_fishing.HandsOnFishing;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * {@code /angler}: an operator's hand on players' angling experience (level 2, as {@code /experience}).
 * <ul>
 *   <li>{@code /angler xp add <players> <amount>} (a negative amount takes), {@code /angler xp set <players> <amount>}</li>
 *   <li>{@code /angler level set <players> <level>}: the experience at the start of that level</li>
 *   <li>{@code /angler query <player>}: level and experience</li>
 *   <li>{@code /angler reset <players>}: experience and the whole record (the journal) gone</li>
 * </ul>
 * Each change is sent to the player's client at once.
 */
public final class AnglerCommand {
    private static final String KEY = "commands." + HandsOnFishing.MOD_ID + ".angler.";

    private AnglerCommand() {
    }

    public static void onRegister(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("angler").requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("xp")
                        .then(Commands.literal("add").then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer())
                                        .executes(context -> change(context, false)))))
                        .then(Commands.literal("set").then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(0))
                                        .executes(context -> change(context, true))))))
                .then(Commands.literal("level")
                        .then(Commands.literal("set").then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, AnglerProgress.MAX_LEVEL))
                                        .executes(AnglerCommand::setLevel)))))
                .then(Commands.literal("query").then(Commands.argument("target", EntityArgument.player())
                        .executes(AnglerCommand::query)))
                .then(Commands.literal("reset").then(Commands.argument("targets", EntityArgument.players())
                        .executes(AnglerCommand::reset))));
    }

    private static int change(CommandContext<CommandSourceStack> context, boolean set) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int amount = IntegerArgumentType.getInteger(context, "amount");
        for (ServerPlayer player : targets) {
            AnglerProgress progress = AnglerProgress.of(player);
            progress.setXp(set ? amount : progress.xp() + amount);
            AnglerNetwork.sync(player);
        }
        report(context, targets, set ? "xp.set" : "xp.add", amount);
        return targets.size();
    }

    private static int setLevel(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int level = IntegerArgumentType.getInteger(context, "level");
        for (ServerPlayer player : targets) {
            AnglerProgress progress = AnglerProgress.of(player);
            progress.setXp(AnglerProgress.xpFor(level));
            // The level outright: its journal gates are let pass.
            progress.passGates(level);
            AnglerNetwork.sync(player);
        }
        report(context, targets, "level", level);
        return targets.size();
    }

    private static int query(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "target");
        AnglerProgress progress = AnglerProgress.of(player);
        int level = progress.level();
        context.getSource().sendSuccess(() -> Component.translatable(KEY + "query", player.getDisplayName(), level,
                Component.translatable("rank." + HandsOnFishing.MOD_ID + "." + level), progress.xp()), false);
        // The pace, for tuning the marks: how often a fish comes, the experience an hour of fishing, the kinds most caught.
        double minutes = progress.fishingTicks() / 1200.0D;
        int catches = progress.catches();
        String every = catches == 0 ? "-" : String.format(Locale.ROOT, "%.0f", minutes * 60.0D / catches);
        String hourly = minutes <= 0.0D ? "-" : String.format(Locale.ROOT, "%.0f", progress.xp() / minutes * 60.0D);
        context.getSource().sendSuccess(() -> Component.translatable(KEY + "query.pace", catches, String.format(Locale.ROOT, "%.0f", minutes),
                every, hourly), false);
        long time = player.level().getGameTime();
        List<Item> most = FishGuide.kinds().stream().filter(kind -> progress.record(kind) != null)
                .sorted(Comparator.comparingInt((Item kind) -> progress.record(kind).count()).reversed()).limit(5).toList();
        MutableComponent fresh = Component.empty();
        for (Item kind : most) {
            fresh.append(Component.literal(fresh.getSiblings().isEmpty() ? "" : ", ")).append(new ItemStack(kind).getHoverName())
                    .append(String.format(Locale.ROOT, " %d (%.2f)", progress.record(kind).count(), progress.freshness(kind, time)));
        }
        context.getSource().sendSuccess(() -> Component.translatable(KEY + "query.fresh", fresh), false);
        if (level < AnglerProgress.level(progress.xp())) {
            List<LevelGates.Need> needs = LevelGates.missing(progress, level + 1);
            if (!needs.isEmpty()) {
                context.getSource().sendSuccess(() -> Component.translatable(KEY + "query.gate", level + 1, LevelGates.text(needs.get(0))), false);
            }
        }
        return level;
    }

    private static int reset(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        for (ServerPlayer player : targets) {
            AnglerProgress.of(player).reset();
            AnglerNetwork.sync(player);
        }
        report(context, targets, "reset", 0);
        return targets.size();
    }

    private static void report(CommandContext<CommandSourceStack> context, Collection<ServerPlayer> targets, String what, int amount) {
        Component who = targets.size() == 1 ? targets.iterator().next().getDisplayName() : Component.literal(String.valueOf(targets.size()));
        String key = KEY + what + (targets.size() == 1 ? ".single" : ".multiple");
        context.getSource().sendSuccess(() -> Component.translatable(key, amount, who), true);
    }
}
