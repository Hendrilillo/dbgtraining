package com.hendrilillo.dbgtraining;

import com.hendrilillo.dbgtraining.physique.PhysiqueData;
import com.hendrilillo.dbgtraining.physique.PhysiqueStat;
import com.hendrilillo.dbgtraining.training.TrainingManager;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.Locale;

/**
 * /train (alias /entrenar) opens the training menu.
 * /dbgtraining physique [player]            shows a body summary.
 * /dbgtraining physique set player stat n   (op) sets a physique value 0-1000.
 * /dbgtraining fatigue reset [player]       (op) clears fatigue.
 */
@Mod.EventBusSubscriber(modid = DbgTraining.MOD_ID)
public final class TrainingCommands {

    private TrainingCommands() { }

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent event) {
        var d = event.getDispatcher();
        d.register(Commands.literal("train").executes(c -> openMenu(c.getSource())));
        d.register(Commands.literal("entrenar").executes(c -> openMenu(c.getSource())));

        d.register(Commands.literal("dbgtraining")
                .then(Commands.literal("physique")
                        .executes(c -> show(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> show(c.getSource(), EntityArgument.getPlayer(c, "player"))))
                        .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("stat", StringArgumentType.word())
                                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                        Arrays.stream(PhysiqueStat.values()).map(s -> s.name().toLowerCase(Locale.ROOT)), b))
                                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0, PhysiqueStat.MAX))
                                                        .executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "player"),
                                                                StringArgumentType.getString(c, "stat"),
                                                                DoubleArgumentType.getDouble(c, "value"))))))))
                .then(Commands.literal("fatigue").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("reset")
                                .executes(c -> resetFatigue(c.getSource(), c.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(c -> resetFatigue(c.getSource(), EntityArgument.getPlayer(c, "player")))))));
    }

    private static int openMenu(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        TrainingManager.sendStatus(source.getPlayerOrException(), true);
        return 1;
    }

    private static int show(CommandSourceStack source, ServerPlayer player) {
        PhysiqueData d = PhysiqueData.get(player);
        source.sendSuccess(() -> Component.translatable("cmd.dbgtraining.physique", player.getDisplayName(),
                Component.translatable(d.bodyState().translationKey()),
                (int) d.get(PhysiqueStat.MUSCLE), (int) d.get(PhysiqueStat.FAT), (int) d.get(PhysiqueStat.ENDURANCE),
                (int) d.get(PhysiqueStat.CARDIO), (int) d.get(PhysiqueStat.CONDITIONING), (int) d.fatigue()), false);
        return 1;
    }

    private static int set(CommandSourceStack source, ServerPlayer player, String statName, double value) {
        PhysiqueStat stat;
        try {
            stat = PhysiqueStat.valueOf(statName.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.translatable("cmd.dbgtraining.unknown_stat", statName));
            return 0;
        }
        PhysiqueData d = PhysiqueData.get(player);
        d.set(stat, value);
        d.save(player);
        return show(source, player);
    }

    private static int resetFatigue(CommandSourceStack source, ServerPlayer player) {
        PhysiqueData d = PhysiqueData.get(player);
        d.setFatigue(0);
        d.save(player);
        return show(source, player);
    }
}
