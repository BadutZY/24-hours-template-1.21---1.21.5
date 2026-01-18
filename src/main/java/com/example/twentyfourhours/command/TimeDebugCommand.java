package com.example.twentyfourhours.command;

import com.example.twentyfourhours.TimeDataManager;
import com.example.twentyfourhours.TimeManager;
import com.example.twentyfourhours.config.ModConfig;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

public class TimeDebugCommand {

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("24hdebug")
                .requires(source -> source.hasPermissionLevel(0))
                .executes(TimeDebugCommand::debugTime)
        );

        dispatcher.register(CommandManager.literal("24hsync")
                .requires(source -> source.hasPermissionLevel(0))
                .executes(TimeDebugCommand::forceSync)
        );
    }

    private static int debugTime(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();
        ModConfig config = ModConfig.getInstance();

        source.sendFeedback(() -> Text.literal("=== 24 Hours MOD Debug Info ==="), false);
        source.sendFeedback(() -> Text.literal("Mod Enabled: " + config.enabled), false);
        source.sendFeedback(() -> Text.literal("Time Mode: " + config.timeMode), false);

        if (config.isManualMode()) {
            source.sendFeedback(() -> Text.literal("Manual Start Time: " +
                    config.manualStartHour + ":" + config.manualStartMinute), false);
        } else {
            source.sendFeedback(() -> Text.literal("Country: " + config.selectedCountry), false);
        }

        source.sendFeedback(() -> Text.literal("Elapsed Seconds: " +
                TimeDataManager.getElapsedSeconds()), false);

        ServerWorld world = source.getWorld();
        if (world.getRegistryKey() == World.OVERWORLD) {
            // Check doDaylightCycle gamerule
            boolean daylightCycle = world.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE);
            source.sendFeedback(() -> Text.literal("doDaylightCycle: " + daylightCycle +
                    (daylightCycle ? " [WARNING: Should be FALSE!]" : " [OK]")), false);

            long worldTime = world.getTimeOfDay();
            long timeOfDay = worldTime % 24000;
            long day = worldTime / 24000;

            source.sendFeedback(() -> Text.literal("Current World Time: " + worldTime), false);
            source.sendFeedback(() -> Text.literal("Current Day: " + day), false);
            source.sendFeedback(() -> Text.literal("Time of Day: " + timeOfDay + " ticks"), false);

            long calculatedTime = TimeManager.calculateRealWorldTime(config);
            source.sendFeedback(() -> Text.literal("Calculated Time: " + calculatedTime + " ticks"), false);
            source.sendFeedback(() -> Text.literal("Difference: " + (calculatedTime - timeOfDay) + " ticks"), false);
        }

        source.sendFeedback(() -> Text.literal("Formatted Time: " +
                TimeManager.getFormattedTime(world)), false);

        return 1;
    }

    private static int forceSync(CommandContext<ServerCommandSource> context) {
        ServerCommandSource source = context.getSource();

        source.sendFeedback(() -> Text.literal("Forcing time sync..."), true);

        // Disable doDaylightCycle jika belum
        for (ServerWorld world : source.getServer().getWorlds()) {
            if (world.getRegistryKey() == World.OVERWORLD) {
                world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, source.getServer());
            }
        }

        TimeManager.forceReset();

        for (int i = 0; i < 100; i++) {
            TimeManager.updateServerTime(source.getServer());
        }

        source.sendFeedback(() -> Text.literal("Time sync completed (100x updates)!"), true);
        source.sendFeedback(() -> Text.literal("doDaylightCycle has been disabled"), true);

        return 1;
    }
}