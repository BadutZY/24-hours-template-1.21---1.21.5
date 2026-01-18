package com.example.twentyfourhours;

import com.example.twentyfourhours.command.TimeDebugCommand;
import com.example.twentyfourhours.config.ModConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TwentyFourHoursMod implements ModInitializer {
    public static final String MOD_ID = "twentyfourhours";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static MinecraftServer currentServer;
    private static long lastUpdateTick = 0;
    private static final long UPDATE_INTERVAL = 1; // Update setiap tick untuk akurasi maksimal
    private static boolean wasEnabled = false;
    private static int aggressiveSyncCounter = 0; // Counter untuk aggressive sync setelah load

    @Override
    public void onInitialize() {
        LOGGER.info("24 Hours MOD Initializing...");

        // Load config
        ModConfig.load();
        wasEnabled = ModConfig.getInstance().enabled;

        // Register debug commands
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            TimeDebugCommand.register(dispatcher);
        });

        // Register config change listener
        ModConfig.addChangeListener(config -> {
            if (currentServer != null) {
                boolean isNowEnabled = config.enabled;

                // Cek apakah mod baru diaktifkan
                if (isNowEnabled && !wasEnabled) {
                    LOGGER.info("Mod just enabled - initializing time tracking");
                    TimeDataManager.forceReset(currentServer);
                    TimeManager.forceReset(); // Reset time sync tracker

                    // DISABLE doDaylightCycle
                    for (ServerWorld world : currentServer.getWorlds()) {
                        if (world.getRegistryKey() == World.OVERWORLD) {
                            world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, currentServer);
                            LOGGER.info("Disabled doDaylightCycle via config change");
                        }
                    }

                    // Force sync waktu
                    for (int i = 0; i < 10; i++) {
                        TimeManager.updateServerTime(currentServer);
                    }
                }
                // Cek apakah mod baru dimatikan
                else if (!isNowEnabled && wasEnabled) {
                    LOGGER.info("Mod just disabled");
                    TimeDataManager.clearTracking();

                    // RE-ENABLE doDaylightCycle
                    for (ServerWorld world : currentServer.getWorlds()) {
                        if (world.getRegistryKey() == World.OVERWORLD) {
                            world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(true, currentServer);
                            LOGGER.info("Re-enabled doDaylightCycle via config change");
                        }
                    }
                }
                // Mod masih enabled, config berubah
                else if (isNowEnabled) {
                    LOGGER.info("Config changed while mod enabled - forcing time sync");
                    TimeDataManager.forceReset(currentServer);
                    TimeManager.forceReset(); // Reset time sync tracker

                    for (int i = 0; i < 10; i++) {
                        TimeManager.updateServerTime(currentServer);
                    }
                }

                // Update status dan save
                wasEnabled = isNowEnabled;
                TimeDataManager.updateModStatus(currentServer, isNowEnabled);
            }
        });

        // Register server lifecycle events
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            currentServer = server;
            LOGGER.info("Server started - Loading time data");

            // Load data waktu dari file
            TimeDataManager.loadTimeData(server);

            ModConfig config = ModConfig.getInstance();

            // Jika mod enabled, initialize tracking
            if (config.enabled) {
                LOGGER.info("Mod is enabled - initializing time tracking");
                TimeDataManager.initializeTracking(server);
                TimeManager.forceReset(); // Reset time sync tracker

                // DISABLE doDaylightCycle - kita yang kontrol waktu
                for (ServerWorld world : server.getWorlds()) {
                    if (world.getRegistryKey() == World.OVERWORLD) {
                        world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, server);
                        LOGGER.info("Disabled doDaylightCycle - 24 Hours Mod now controls time");
                    }
                }

                // AGGRESSIVE SYNC - Force sync waktu berkali-kali
                LOGGER.info("Starting aggressive time sync...");
                for (int i = 0; i < 50; i++) {
                    TimeManager.updateServerTime(server);
                }

                // Set counter untuk aggressive sync di tick event
                aggressiveSyncCounter = 100; // Sync agresif selama 100 ticks (5 detik)

                wasEnabled = true;
                TimeDataManager.updateModStatus(server, true);

                LOGGER.info("Initial time sync completed");
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            LOGGER.info("Server stopping - saving time data");

            // Save data sebelum server stop
            if (ModConfig.getInstance().enabled) {
                TimeDataManager.saveTimeData(server);
            } else {
                // Re-enable doDaylightCycle jika mod disabled
                for (ServerWorld world : server.getWorlds()) {
                    if (world.getRegistryKey() == World.OVERWORLD) {
                        world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(true, server);
                        LOGGER.info("Re-enabled doDaylightCycle");
                    }
                }
            }

            currentServer = null;
        });

        // Register server tick event
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ModConfig config = ModConfig.getInstance();

            if (config.enabled) {
                long currentTick = server.getTicks();

                // Aggressive sync mode selama beberapa detik pertama
                if (aggressiveSyncCounter > 0) {
                    TimeManager.updateServerTime(server);
                    aggressiveSyncCounter--;

                    if (aggressiveSyncCounter == 0) {
                        LOGGER.info("Aggressive sync completed - switching to normal mode");
                    }
                }
                // Normal mode - update setiap tick
                else if (currentTick - lastUpdateTick >= UPDATE_INTERVAL) {
                    TimeManager.updateServerTime(server);
                    lastUpdateTick = currentTick;

                    // Auto-save data setiap 20 detik (400 ticks)
                    if (currentTick % 400 == 0) {
                        TimeDataManager.saveTimeData(server);
                    }
                }
            }
        });

        LOGGER.info("24 Hours MOD Initialized successfully!");
    }

    public static MinecraftServer getCurrentServer() {
        return currentServer;
    }

    /**
     * Force sync waktu - dipanggil dari client saat config berubah
     */
    public static void forceSyncTime() {
        if (currentServer != null) {
            LOGGER.info("Force syncing time from client...");

            // Reset tracking
            TimeDataManager.forceReset(currentServer);
            TimeManager.forceReset(); // Reset time sync tracker

            // AGGRESSIVE force update waktu
            for (int i = 0; i < 50; i++) {
                TimeManager.updateServerTime(currentServer);
            }

            // Set aggressive sync counter
            aggressiveSyncCounter = 100;

            lastUpdateTick = currentServer.getTicks();

            LOGGER.info("Force sync completed");
        }
    }
}