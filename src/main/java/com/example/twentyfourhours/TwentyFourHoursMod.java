package com.example.twentyfourhours;

import com.example.twentyfourhours.config.ModConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TwentyFourHoursMod implements ModInitializer {
    public static final String MOD_ID = "twentyfourhours";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static MinecraftServer currentServer;
    private static long lastUpdateTick = 0;
    private static final long UPDATE_INTERVAL = 1; // Update setiap tick untuk akurasi maksimal
    private static boolean wasEnabled = false;

    @Override
    public void onInitialize() {
        LOGGER.info("24 Hours MOD Initializing...");

        // Load config
        ModConfig.load();
        wasEnabled = ModConfig.getInstance().enabled;

        // Register config change listener
        ModConfig.addChangeListener(config -> {
            if (currentServer != null) {
                boolean isNowEnabled = config.enabled;

                // Cek apakah mod baru diaktifkan
                if (isNowEnabled && !wasEnabled) {
                    LOGGER.info("Mod just enabled - initializing time tracking");
                    TimeDataManager.forceReset(currentServer);

                    // Force sync waktu
                    for (int i = 0; i < 10; i++) {
                        TimeManager.updateServerTime(currentServer);
                    }
                }
                // Cek apakah mod baru dimatikan
                else if (!isNowEnabled && wasEnabled) {
                    LOGGER.info("Mod just disabled");
                    TimeDataManager.clearTracking();
                }
                // Mod masih enabled, config berubah
                else if (isNowEnabled) {
                    LOGGER.info("Config changed while mod enabled - forcing time sync");
                    TimeDataManager.forceReset(currentServer);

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

                // Force sync waktu beberapa kali untuk memastikan
                for (int i = 0; i < 10; i++) {
                    TimeManager.updateServerTime(server);
                }

                wasEnabled = true;
                TimeDataManager.updateModStatus(server, true);
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            LOGGER.info("Server stopping - saving time data");

            // Save data sebelum server stop
            if (ModConfig.getInstance().enabled) {
                TimeDataManager.saveTimeData(server);
            }

            currentServer = null;
        });

        // Register server tick event
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ModConfig config = ModConfig.getInstance();

            if (config.enabled) {
                long currentTick = server.getTicks();

                // Update setiap tick untuk akurasi maksimal
                if (currentTick - lastUpdateTick >= UPDATE_INTERVAL) {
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

            // Force update waktu
            for (int i = 0; i < 10; i++) {
                TimeManager.updateServerTime(currentServer);
            }

            lastUpdateTick = currentServer.getTicks();
        }
    }
}